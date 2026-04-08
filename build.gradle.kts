// Top‑level build script for AndroidOCR project

// Android Gradle Plugin version (must match your Android Studio setup)
val agpVersion = "8.5.0"

// Kotlin version
val kotlinVersion = "1.9.25"

plugins {
    // No plugins at root level – configure via app/build.gradle.kts
}

// Configure repositories for all projects
allprojects {
    repositories {
        google()
        mavenCentral()
    }
}

// Optional: Add global task or configuration if needed
// This is where you might set up global Android SDK paths if not detected automatically