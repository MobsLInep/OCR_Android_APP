// Top‑level settings for the AndroidOCR project
rootProject.name = "AndroidOCR"
include(":app")

pluginManagement {
    repositories {
        // Gradle Plugin Portal for the Android Gradle plugin
        gradlePluginPortal()
        // Google Maven repository – required for Android plugins & libraries
        google()
        // Central Maven repository for any other plugins
        mavenCentral()
    }
    // No version declarations here – they are supplied in the root build script
}
