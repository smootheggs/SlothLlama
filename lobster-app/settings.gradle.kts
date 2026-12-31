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
        // (1.46.8) Robolectric's Android jars (for the screen check only) from Google Cloud's mirror
        // of Maven Central, as in SlothLlama 2.95.7: Maven Central answered 429 for them. Only that
        // module comes from here, and each jar is checked against the SHA-256 pinned in
        // app/build.gradle.kts before a test sees it.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralGoogleMirror"
            content { includeModule("org.robolectric", "android-all-instrumented") }
        }
        mavenCentral()
    }
}

// The SlothLobster: SlothLlama's sister app, the only one of the two that goes online.
// A separate build from android-project/, so SlothLlama's APK can never pick up its network code.
rootProject.name = "SlothLobster"
include(":app")
