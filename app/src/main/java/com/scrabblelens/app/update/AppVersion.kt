package com.scrabblelens.app.update

/**
 * Versions are semver (MAJOR.MINOR.PATCH, from the VERSION file at the repo root). The
 * versionCode is derived from them, so a higher version always installs as an update:
 * major * 1_000_000 + minor * 1_000 + patch. Keep in step with app/build.gradle.kts.
 */
object AppVersion {
    private val SEMVER = Regex("""(\d+)\.(\d+)\.(\d+)""")

    /** The versionCode of [name], or null if it isn't MAJOR.MINOR.PATCH within range. */
    fun code(name: String): Int? {
        val (major, minor, patch) = SEMVER.matchEntire(name.trim())?.destructured ?: return null
        val parts = listOf(major, minor, patch).map { it.toIntOrNull() ?: return null }
        if (parts[0] > 2000 || parts[1] > 999 || parts[2] > 999) return null
        return parts[0] * 1_000_000 + parts[1] * 1_000 + parts[2]
    }
}
