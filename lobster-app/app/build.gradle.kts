import java.security.MessageDigest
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
        versionCode = 70
        versionName = "1.46.6"
        manifestPlaceholders["appLabel"] = "SlothLobster"
        // (1.45.1) 64-bit ARM only, like SlothLlama: every device it runs on is arm64, and the one
        // native library it carries (Compose's libandroidx.graphics.path) came for four CPUs, which
        // the strict APK check rightly refused.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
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
    // (CI) Robolectric's Android jars come through Gradle, which caches them (and retries), instead of
    // Robolectric fetching them from Maven Central inside every test run, where a refused download
    // (429) failed all the pages as if they had crashed. It needs two (Robolectric 4.14.1, instrumented
    // i7): the SDK each test runs on (every test here is @Config(sdk = [34]), Android 14, build
    // 10818077), and (1.43.3) the newest SDK it supports, whose framework resources it always reads
    // as the "compile SDK" (Android 15, build 12650502; AndroidTestEnvironment.loadAppPackage). With
    // only the first, every test stopped at "no artifacts found for ... 15-robolectric-12650502-i7".
    // The tests are told each jar's exact path (robolectric-deps.properties: coordinates = file);
    // both are checked here, before any test starts, and printed. Bump them with Robolectric.
    val robolectricSdkVersions = listOf("14-robolectric-10818077-i7", "15-robolectric-12650502-i7")
    // (CI) Each jar's SHA-256, pinned from the run that first printed them (2026-12-26). A jar
    // that doesn't match is never handed to the tests: a bad copy in the shared folder is set
    // aside and fetched again, and one that still doesn't match stops the build.
    val robolectricSha256 = mapOf(
        "14-robolectric-10818077-i7" to "3fdac2d463f431c6b8d83b9d0ca739e795de75fffedee648c6761bd4bd864701",
        "15-robolectric-12650502-i7" to "33c2d7cc4186d4605269d5d411fa1818972c5b30a9f70bfbbd3d430b076af52f"
    )
    // One configuration per jar: in one, Gradle would keep only the newer version of the same module.
    val robolectricSdks = robolectricSdkVersions.associateWith { version ->
        configurations.create("robolectricSdk" + version.substringBefore('-')) { isTransitive = false }.also {
            dependencies.add(it.name, "org.robolectric:android-all-instrumented:$version")
        }
    }
    val robolectricDeps = layout.buildDirectory.file("robolectric-deps/robolectric-deps.properties")
    // (CI) A folder kept by one cache that every job and run shares (-ProbolectricJarDir), so
    // Maven Central serves these jars once per version, not once per job: with three jobs each
    // fetching some 300 MB on a cold cache it answered 429. A jar already there is used as is;
    // one fetched through Gradle is copied there for the cache to keep.
    val robolectricJarDir = providers.gradleProperty("robolectricJarDir").orNull?.let { File(it) }
    val writeRobolectricDeps = tasks.register("writeRobolectricDeps") {
        val resolved = robolectricSdks.mapValues { it.value.incoming.artifacts.resolvedArtifacts }
        val out = robolectricDeps
        val keep = robolectricJarDir
        outputs.file(out)
        // Cheap, and it must look at the folder every time.
        outputs.upToDateWhen { false }
        val pins = robolectricSha256
        doLast {
            fun sha256(f: File): String {
                val digest = MessageDigest.getInstance("SHA-256")
                f.inputStream().use { input ->
                    val buf = ByteArray(1 shl 20)
                    while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
                }
                return digest.digest().joinToString("") { "%02x".format(it) }
            }
            val props = Properties()
            for (version in robolectricSdkVersions) {
                val name = "android-all-instrumented-$version.jar"
                val want = pins.getValue(version)
                val kept = keep?.let { File(it, name) }?.takeIf { it.isFile && it.length() > 1_000_000 }?.takeIf { f ->
                    (sha256(f) == want).also { ok ->
                        if (!ok) {
                            logger.warn("Robolectric's Android jar $version in the shared folder isn't the pinned one: set aside, fetching it again")
                            f.delete()
                        }
                    }
                }
                val jar = kept ?: run {
                    // Only now is Maven Central asked, and only for a jar the folder doesn't hold.
                    val artifacts = resolved.getValue(version)
                    val found = artifacts.get().filter {
                        val id = it.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier
                        id?.group == "org.robolectric" && id.module == "android-all-instrumented" && id.version == version
                    }
                    val fetched = found.singleOrNull()?.file
                    check(fetched != null && fetched.isFile && fetched.length() > 0) {
                        "Robolectric's Android jar $version didn't resolve as one file: " + artifacts.get().map { "${it.id} -> ${it.file}" }
                    }
                    // Checked before it's kept, so a wrong jar never reaches the shared cache.
                    val sha = sha256(fetched)
                    check(sha == want) {
                        "Robolectric's Android jar $version has SHA-256 $sha, not the pinned $want: not used. " +
                            "If Robolectric was bumped, pin the new jar's hash; otherwise the download was changed or damaged."
                    }
                    keep?.let { dir ->
                        dir.mkdirs()
                        fetched.copyTo(File(dir, name), overwrite = true)
                        logger.warn("Robolectric's Android jar $version wasn't in the shared folder: fetched and kept (if this shows on every run, the workflow's cache key is out of date)")
                    }
                    fetched
                }
                // Both ways here, the jar has just been checked against [want].
                props.setProperty("org.robolectric:android-all-instrumented:$version", jar.absolutePath)
                logger.lifecycle("Robolectric's Android jar: ${jar.absolutePath} (${jar.length() / 1_000_000} MB, SHA-256 $want, as pinned)")
            }
            val file = out.get().asFile
            file.parentFile.mkdirs()
            file.writer().use { props.store(it, null) }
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
