pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        // Explicitly add Google Maven for KSP plugin resolution
        maven("https://dl.google.com/dl/android/androidstudio/ksp")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
    // Note: KSP repository is only available in pluginManagement for buildscript classpath
}

rootProject.name = "ZeusTv"
include(":app")

// Enable version catalogs for plugins
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")