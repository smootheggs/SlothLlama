pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // (2.95.7) Robolectric's two Android jars (about 150 MB each, for the screen check and the
        // previews only) come from Google Cloud's mirror of Maven Central: Maven Central itself
        // answered 429 (too many requests) to CI for them, three times running. Only that module
        // is taken from here, and each jar is checked against the SHA-256 pinned in
        // app/build.gradle.kts before any test sees it, so the mirror can't change what runs.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralGoogleMirror"
            content { includeModule("org.robolectric", "android-all-instrumented") }
        }
        mavenCentral()
    }
}

rootProject.name = "LocalMind"
include(":app")
include(":llama")
