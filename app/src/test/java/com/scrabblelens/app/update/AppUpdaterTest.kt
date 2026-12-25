package com.scrabblelens.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdaterTest {
    private val url = "https://github.com/filiprak/scrabble-lens/releases/download/latest/scrabble-lens.apk"

    private fun release(name: String, asset: String = "scrabble-lens.apk") = """
        {"tag_name": "latest", "name": "$name",
         "assets": [{"name": "other.txt", "size": 1, "browser_download_url": "https://example.com/1"},
                    {"name": "$asset", "size": 6206461, "browser_download_url": "$url"}]}
    """

    @Test
    fun readsVersionFromTheReleaseTitle() {
        assertEquals(
            AppUpdate("1.2.3", 1_002_003, url, 6206461),
            AppUpdater.parseRelease(release("Latest build (1.2.3)")),
        )
    }

    @Test
    fun noUpdateWithoutAVersionOrApk() {
        assertNull(AppUpdater.parseRelease(release("Latest build")))
        assertNull(AppUpdater.parseRelease(release("Latest build (1.0.0-42)")))
        assertNull(AppUpdater.parseRelease(release("Latest build (1.2.3)", asset = "other.apk")))
    }

    @Test
    fun higherVersionsGetHigherCodes() {
        val ordered = listOf("1.0.0", "1.0.1", "1.0.999", "1.1.0", "1.999.999", "2.0.0", "10.0.0")
        assertEquals(ordered, ordered.sortedBy { AppVersion.code(it) })
        assertNull(AppVersion.code("1.1000.0"))
        assertNull(AppVersion.code("1.2"))
    }
}
