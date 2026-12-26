import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.slothlobster"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.slothlobster"
        minSdk = 29
        targetSdk = 35
        versionCode = 59
        versionName = "1.43.2"
        manifestPlaceholders["appLabel"] = "SlothLobster"
    }

    // Signed with the same private key as SlothLlama (the SLOTH_KEYSTORE_* secrets), so only you
    // can publish an update that installs over it. Without the secrets, CI builds the debug APK.
    val releaseKeystore = System.getenv("SLOTH_KEYSTORE")?.let { file(it) }?.takeIf { it.isFile }

    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storeType = "pkcs12"
                storePassword = System.getenv("SLOTH_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SLOTH_KEY_ALIAS") ?: "slothllama"
                keyPassword = System.getenv("SLOTH_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = false
            isShrinkResources = false
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "SlothLobster Dev"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkReleaseBuilds = false
        // Every finding as text too (build/reports/lint-results-debug.txt): CI prints its errors and
        // keeps it with the HTML report. (A "stdout" file here only made a file of that name.)
        textReport = true
        // ProduceStateDoesNotAssignValue is off, the one check off for the whole app: under this AGP's
        // lint (8.7) it reports every produceState whose producer plainly sets `value` (all 14 in
        // SlothLlama, one in the Lobster), a known false positive (issuetracker 368420773, listed as
        // fixed in Android Studio Ladybug Feature Drop, whose lint is AGP 8.8's). Turn it back on
        // with the AGP update.
        disable += "ProduceStateDoesNotAssignValue"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.browser)
    // The web: pages, searches and feeds. Only this app has these; SlothLlama has none.
    implementation(libs.okhttp)
    // (1.16) Devices in step: Google's authorization for the drive.appdata scope only.
    implementation(libs.play.services.auth)
    implementation(libs.jsoup)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    // (1.21) The radio. Streams go through the OkHttp client above, with its rules.
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}

// (1.33) The screen check: the real app on the JVM (Robolectric), opened on every page, upright and
// sideways. Only with -PscreenCheck, which CI's "screens" job passes: the APK and the ordinary unit
// tests never compile or download any of this.
if (project.hasProperty("screenCheck")) {
    android.sourceSets.getByName("test").java.srcDir("src/screens/java")
    // (CI) Robolectric's Android 14 jar comes through Gradle, which caches it (and retries), instead of
    // Robolectric fetching it from Maven Central inside every test run, where a refused download
    // (429) failed all the pages as if they had crashed. Every test here is @Config(sdk = [34]); the
    // version must match Robolectric's (4.14.1: Android 14, build 10818077, instrumented i7).
    // (1.43.2) The tests are told the jar's exact path, as Robolectric's robolectric-deps.properties
    // (coordinates = file), rather than a folder it searches by file name: the folder (1.43.1)
    // came up empty-handed on CI. The path is checked here, before any test starts, and printed.
    val robolectricSdkVersion = "14-robolectric-10818077-i7"
    val robolectricSdk = configurations.create("robolectricSdk") { isTransitive = false }
    dependencies { robolectricSdk("org.robolectric:android-all-instrumented:$robolectricSdkVersion") }
    val robolectricDeps = layout.buildDirectory.file("robolectric-deps/robolectric-deps.properties")
    val writeRobolectricDeps = tasks.register("writeRobolectricDeps") {
        val artifacts = robolectricSdk.incoming.artifacts.resolvedArtifacts
        val out = robolectricDeps
        inputs.files(robolectricSdk)
        outputs.file(out)
        doLast {
            val found = artifacts.get().filter {
                val id = it.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier
                id?.group == "org.robolectric" && id.module == "android-all-instrumented" && id.version == robolectricSdkVersion
            }
            val jar = found.singleOrNull()?.file
            check(jar != null && jar.isFile && jar.length() > 0) {
                "Robolectric's Android jar didn't resolve as one file: " + artifacts.get().map { "${it.id} -> ${it.file}" }
            }
            val props = Properties()
            props.setProperty("org.robolectric:android-all-instrumented:$robolectricSdkVersion", jar.absolutePath)
            val file = out.get().asFile
            file.parentFile.mkdirs()
            file.writer().use { props.store(it, null) }
            logger.lifecycle("Robolectric's Android jar: ${jar.absolutePath} (${jar.length() / 1_000_000} MB)")
        }
    }
    android.testOptions.unitTests.isIncludeAndroidResources = true
    android.testOptions.unitTests.all {
        it.systemProperty("roborazzi.test.record", "true")
        it.dependsOn(writeRobolectricDeps)
        it.systemProperty("robolectric-deps.properties", robolectricDeps.get().asFile.absolutePath)
        // A failed test says why in the log (the whole message and its causes), not only where.
        it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        // (2.27.1) Each test starts the whole app on the JVM, and Robolectric keeps a little of every
        // start: 60 in one JVM ran out of Gradle's 512 MB (the last ten upright pages failed with
        // OutOfMemoryError). More room, and a fresh JVM every 15 tests.
        it.maxHeapSize = "3g"
        it.forkEvery = 15
    }
    dependencies {
        testImplementation("org.robolectric:robolectric:4.14.1")
        testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
        testImplementation(platform(libs.androidx.compose.bom))
        testImplementation("androidx.compose.ui:ui-test-junit4")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
}
