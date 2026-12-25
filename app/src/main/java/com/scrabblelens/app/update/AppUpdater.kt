package com.scrabblelens.app.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.scrabblelens.app.BuildConfig
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** A build published on GitHub. [apkUrl] is the API address, which also works for a private repo. */
data class AppUpdate(val versionName: String, val versionCode: Int, val apkUrl: String, val sizeBytes: Long)

/** GitHub hides a private repository unless the request carries a token that can read it. */
class NoAccessException : IOException("GitHub: no access to the repository")

/**
 * Self-update from the rolling "latest" GitHub release that CI publishes (see
 * .github/workflows/android.yml). The release title carries the semver version:
 * "Latest build (1.2.3)"; the versionCode is derived from it ([AppVersion]).
 */
object AppUpdater {
    private const val RELEASE_API = "https://api.github.com/repos/filiprak/scrabble-lens/releases/tags/latest"
    private const val APK_NAME = "scrabble-lens.apk"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private val client by lazy { OkHttpClient() }

    /** OkHttp drops the token when GitHub redirects the download to another host. */
    private fun request(url: String, accept: String, token: String): Request = Request.Builder()
        .url(url)
        .header("Accept", accept)
        .header("User-Agent", "ScrabbleLens/${BuildConfig.VERSION_NAME}")
        .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
        .build()

    /** The newest published build, or null if the release has no usable APK. */
    suspend fun latest(token: String): AppUpdate? = withContext(Dispatchers.IO) {
        client.newCall(request(RELEASE_API, "application/vnd.github+json", token)).execute().use { response ->
            if (response.code in listOf(401, 403, 404)) throw NoAccessException()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            parseRelease(response.body.string())
        }
    }

    fun isNewer(update: AppUpdate): Boolean = update.versionCode > BuildConfig.VERSION_CODE

    /** Downloads the APK into the app cache, reporting progress in 0..1. */
    suspend fun download(context: Context, update: AppUpdate, token: String, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() } // older downloads
            val target = File(dir, "scrabble-lens-${update.versionCode}.apk")
            client.newCall(request(update.apkUrl, "application/octet-stream", token)).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body
                val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
                body.byteStream().use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            target
        }

    /** Whether the user allowed this app to install apps ("Install unknown apps"). */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun allowInstallsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Hands the downloaded APK to the system installer, which updates the app in place. */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private val VERSION_IN_TITLE = Regex("""\(([^()]*)\)\s*$""")

    /** Reads version and APK asset from the GitHub release JSON; null if either is missing. */
    internal fun parseRelease(json: String): AppUpdate? {
        val release = JSONObject(json)
        val versionName = VERSION_IN_TITLE.find(release.optString("name"))?.groupValues?.get(1) ?: return null
        val versionCode = AppVersion.code(versionName) ?: return null
        val assets = release.optJSONArray("assets") ?: return null
        val asset = (0 until assets.length()).map(assets::getJSONObject)
            .firstOrNull { it.optString("name") == APK_NAME } ?: return null
        val url = asset.optString("url").ifEmpty { return null }
        return AppUpdate(versionName, versionCode, url, asset.optLong("size"))
    }
}
