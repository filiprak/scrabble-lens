buildscript {
    dependencies {
        // AGP 9 runs Kotlin built-in, but needs the Kotlin Gradle plugin on the classpath
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
