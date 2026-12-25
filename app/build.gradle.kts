plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

import java.util.Properties

kotlin {
    jvmToolchain(21)
}

/**
 * Release signing, first match wins:
 * 1. CI env vars: SCRABBLE_LENS_KEYSTORE_FILE, SCRABBLE_LENS_KEYSTORE_PASSWORD, SCRABBLE_LENS_KEY_ALIAS, SCRABBLE_LENS_KEY_PASSWORD
 * 2. A properties file (storeFile, storePassword, keyAlias, keyPassword) at
 *    $SCRABBLE_LENS_KEYSTORE_PROPERTIES or ~/.android-keys/scrabble-lens/keystore.properties
 * 3. Otherwise the debug key, so release builds still work on any machine.
 * Keystores and passwords never live in this repo.
 */
data class ReleaseKey(val file: File, val storePassword: String, val alias: String, val keyPassword: String)

fun env(name: String): String? = providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }

val releaseKey: ReleaseKey? = run {
    env("SCRABBLE_LENS_KEYSTORE_FILE")?.let { path ->
        return@run ReleaseKey(
            file(path),
            env("SCRABBLE_LENS_KEYSTORE_PASSWORD") ?: error("SCRABBLE_LENS_KEYSTORE_PASSWORD not set"),
            env("SCRABBLE_LENS_KEY_ALIAS") ?: error("SCRABBLE_LENS_KEY_ALIAS not set"),
            env("SCRABBLE_LENS_KEY_PASSWORD") ?: error("SCRABBLE_LENS_KEY_PASSWORD not set"),
        )
    }
    val propsFile = file(
        env("SCRABBLE_LENS_KEYSTORE_PROPERTIES")
            ?: "${System.getProperty("user.home")}/.android-keys/scrabble-lens/keystore.properties"
    )
    if (!propsFile.isFile) return@run null
    val p = Properties().apply { propsFile.inputStream().use(::load) }
    ReleaseKey(
        file(p.getProperty("storeFile")),
        p.getProperty("storePassword"),
        p.getProperty("keyAlias"),
        p.getProperty("keyPassword"),
    )
}

/**
 * Semver from the VERSION file, bumped by every commit (see CLAUDE.md). The versionCode is
 * derived from it, so a higher version always installs as an update. Keep the formula in step
 * with update/AppVersion.kt.
 */
val appVersion: String = providers.fileContents(rootProject.layout.projectDirectory.file("VERSION"))
    .asText.get().trim()
val appVersionCode: Int = run {
    val parts = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(appVersion)?.destructured?.toList()
        ?.map(String::toInt)
        ?: error("VERSION must be MAJOR.MINOR.PATCH, got '$appVersion'")
    require(parts[0] <= 2000 && parts[1] <= 999 && parts[2] <= 999) { "VERSION out of range: $appVersion" }
    parts[0] * 1_000_000 + parts[1] * 1_000 + parts[2]
}

android {
    namespace = "com.scrabblelens.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.scrabblelens.app"
        minSdk = 29
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = releaseKey.file
                storePassword = releaseKey.storePassword
                keyAlias = releaseKey.alias
                keyPassword = releaseKey.keyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName(if (releaseKey != null) "release" else "debug")
        }
    }

    // The sample photos are also the UI test's camera
    sourceSets.getByName("androidTest").assets.directories.add("src/test/resources")

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    // UI
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)

    // Camera
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)

    // Updates
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.json) // org.json is only a stub in unit tests

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.compose.ui.test.manifest)
}
