import java.nio.file.Files
import java.security.MessageDigest
import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}


// (2.92.1) Room 2.7 writes Kotlin when run through KSP; keep the Java it wrote with 2.6, so the
// toolchain update changes no database code.
ksp {
    arg("room.generateKotlin", "false")
}

android {
    namespace = "app.localmind.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.localmind.assistant"
        minSdk = 33 // required by the llama.cpp module
        targetSdk = 35
        versionCode = 262
        versionName = "2.95.12"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        manifestPlaceholders["appLabel"] = "SlothLlama"
        // The SlothLobster this build pairs with (its hand-off permission): dev builds pair with dev.
        manifestPlaceholders["lobsterId"] = "app.slothlobster"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    room {
        schemaDirectory("$projectDir/schemas")
    }

    // Release builds are signed with YOUR private key, which never enters the repo: GitHub
    // Actions decodes it from the SLOTH_KEYSTORE_B64 secret and points SLOTH_KEYSTORE at it.
    // Only someone holding that key can publish an update that Android will install over the
    // app (and so inherit its chats). Without the secrets, CI falls back to the debug build.
    val releaseKeystore = System.getenv("SLOTH_KEYSTORE")?.let { file(it) }?.takeIf { it.isFile }

    signingConfigs {
        // The standard Android debug key, committed on purpose so debug builds install over each
        // other. It's public, so debug builds are for development only.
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
            // Not debuggable: adb can't attach or read the app's private files (run-as).
            isDebuggable = false
            // R8 is off here until the trial build below (R8 on, the same keep rules) has held up
            // on the tablet: its optimiser makes Compose noticeably faster, but a missing keep rule
            // would stop the app at launch, and only a device can show that.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
        // (2.17) The trial build: the release with R8's optimiser switched on, installed beside the
        // app under its own name and id (its data is its own), and built with the newer Compose
        // (dependencies below). It's tried on the tablet first; the release takes R8 and the newer
        // Compose only once the trial build has held up. Names aren't obfuscated (proguard-rules.pro),
        // so a crash's stack trace in Diagnostics still reads.
        create("trial") {
            initWith(getByName("release"))
            isMinifyEnabled = true
            isShrinkResources = false
            applicationIdSuffix = ".trial"
            versionNameSuffix = "-trial"
            manifestPlaceholders["appLabel"] = "SlothLlama Trial"
            matchingFallbacks += listOf("release")
            // (2.43) CI builds it unsigned (-PunsignedTrial); the protected sign job signs it.
            signingConfig = when {
                releaseKeystore != null -> signingConfigs.getByName("release")
                providers.gradleProperty("unsignedTrial").isPresent -> null
                else -> signingConfigs.getByName("debug")
            }
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "SlothLlama Dev"
            manifestPlaceholders["lobsterId"] = "app.slothlobster.debug"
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
        // Release builds run "lint vital" by default; skip it so a lint rule can't block a
        // sideloaded build that CI can't preview. Lint still runs on demand (gradle :app:lint).
        checkReleaseBuilds = false
        // Every finding as text too (build/reports/lint-results-debug.txt): CI prints its errors and
        // keeps it with the HTML report. (A "stdout" file here only made a file of that name.)
        textReport = true
        // ProduceStateDoesNotAssignValue is off, the one check off for the whole app: under AGP 8.7's
        // lint it reported every produceState whose producer plainly sets `value` (all 14 in
        // SlothLlama, one in the Lobster), a known false positive (issuetracker 368420773, listed as
        // fixed in Android Studio Ladybug Feature Drop, whose lint is AGP 8.8's). Lint is 8.8.2 now
        // (gradle.properties): turn it back on in a change of its own, once its report is read.
        disable += "ProduceStateDoesNotAssignValue"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // Several libraries (PDFBox among them) carry their own copies of these.
            pickFirsts += listOf("/META-INF/DEPENDENCIES", "/META-INF/LICENSE*", "/META-INF/NOTICE*")
        }
        jniLibs {
            // llama.cpp loads its CPU backends (libggml-cpu-*.so) from nativeLibraryDir at runtime,
            // so native libraries must be extracted on install.
            useLegacyPackaging = true
            // The OpenCL loader is only linked against at build time. The tablet's own driver must
            // be the one that loads, so never ship a copy.
            excludes += "**/libOpenCL.so"
            // libkiwix brings its own C++ runtime; keep one copy if another library does too.
            pickFirsts += "**/libc++_shared.so"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // (1.89) Knowing when the app comes to the front, to sync then.
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    // (2.15) The baseline profile (src/main/baseline-prof.txt) installed on a sideloaded install.
    implementation(libs.androidx.profileinstaller)
    // (2.21) The handwriting notepad (Jetpack Ink: drawing under the pen with the least delay, the
    // stock pen, marker and highlighter, and stroke shapes). Strokes are saved by the app's own
    // checked format (InkCodec), so no Ink parser reads a file.
    implementation(libs.androidx.ink.authoring)
    implementation(libs.androidx.ink.brush)
    implementation(libs.androidx.ink.rendering)
    implementation(libs.androidx.ink.strokes)
    implementation(platform(libs.androidx.compose.bom))
    // (2.17) The trial build tries the newer Compose (1.9: lists as smooth as Views) before the
    // release does; the higher BOM wins for that build only.
    "trialImplementation"(platform(libs.compose.bom.next))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // HTML to text (EPUB books, web pages, Wikipedia articles)
    implementation(libs.jsoup)
    // PDF text for document attachments. Bouncy Castle is only for certificate-encrypted PDFs,
    // which the app doesn't open, so it's left out (about 8 MB).
    implementation(libs.pdfbox.android) {
        exclude(group = "org.bouncycastle")
    }
    // Offline Wikipedia (Kiwix .zim files) in the library. arm64 natives only (abiFilters).
    implementation(libs.libkiwix)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Google AI Edge LiteRT-LM / MediaPipe GenAI Runtime
    implementation(libs.mediapipe.tasks.genai)
    // Read a photo (1.64): bundled text recognition for Latin, Chinese and Japanese scripts, run on
    // the device. Its usage reporting needs the network, which the manifest strips (and CI checks).
    implementation(libs.mlkit.text.latin)
    implementation(libs.mlkit.text.chinese)
    implementation(libs.mlkit.text.japanese)
    // (1.87) The camera inside the app (CameraX): the picture goes straight to the text reader in
    // memory and is never written to storage. A bubble can't count on starting another app's
    // screen (Android 16 cancelled even our own, 1.85.2), so the bubble's Photo tab has its own.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // (1.89) Devices in step: the pairing code as a QR code, shown on one device and read by another.
    implementation(libs.zxing.core)
    implementation(libs.guava.listenablefuture)

    // llama.cpp for GGUF models
    implementation(project(":llama"))
    // Offline speech-to-text (SenseVoice). Not committed (50 MB): CI downloads the release AAR and
    // checks its SHA-256; for a local build run android-project/scripts/fetch-sherpa-onnx.sh first.
    implementation(files("libs/sherpa-onnx-1.13.8.aar"))

    // Unit & UI Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.work.testing)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

// (2.70) Learn › Code's exercise packs (the repository's learn-code/<track>/, made by
// tools/slothcode/build_pack.py) in the APK as assets/code/<track>/, so the exercises can be read
// with no network and no Termux. Only the packs are copied (not learn-code/README.md), and only
// plain files: the app checks each one against PACK.json's SHA-256 before using it.
abstract class BundleCodePacks : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val packs: DirectoryProperty

    @get:OutputDirectory
    abstract val out: DirectoryProperty

    @get:Inject
    abstract val fs: FileSystemOperations

    @TaskAction
    fun copy() {
        // A link could bring a file from outside learn-code/ into the APK: none is followed.
        val root = packs.get().asFile.toPath()
        Files.walk(root).use { all ->
            all.filter { Files.isSymbolicLink(it) }.findFirst().ifPresent { throw GradleException("learn-code: ${root.relativize(it)} is a link") }
        }
        fs.sync {
            from(packs) {
                include("*/PACK.json", "*/LESSONS.json", "*/LICENSE-*.txt", "*/*/*.py", "*/*/*.md")
            }
            into(out.dir("code"))
        }
    }
}

val bundleCodePacks = tasks.register<BundleCodePacks>("bundleCodePacks") {
    packs.set(rootProject.layout.projectDirectory.dir("../learn-code"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleCodePacks, BundleCodePacks::out)
    }
}

// Device previews (1.54): the screens drawn at the Y700's, the Galaxy S25+'s and the Tab S11
// Ultra's sizes, upright and sideways, on the JVM (Robolectric and Roborazzi), as PNGs. Only with
// -PdevicePreviews, which CI's separate "previews" job passes: the APK and the ordinary unit tests
// never compile or download any of this.
if (project.hasProperty("devicePreviews")) {
    android.sourceSets.getByName("test").java.srcDir("src/previews/java")
    // (CI) Robolectric's Android jars come through Gradle, which caches them (and retries), instead of
    // Robolectric fetching them from Maven Central inside every test run, where a refused download
    // (429) failed all the previews as if they had crashed. It needs two (Robolectric 4.14.1, instrumented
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
    // (2.95.12) The Notepad's drawing library is native code. Google publishes the same version built
    // for desktops; with it the screen check runs the real Notepad. For these tests only: it comes in a
    // configuration of its own, on no classpath, so nothing of it can reach the app.
    val inkNative = configurations.create("inkNative") { isTransitive = false }
    dependencies.add(inkNative.name, "androidx.ink:ink-nativeloader-jvm:${libs.versions.ink.get()}@jar")
    val unpackInkNative = tasks.register<Sync>("unpackInkNative") {
        from({ inkNative.map { zipTree(it) } }) { include("**/linux-x86_64/libink.so") }
        eachFile { path = name }
        includeEmptyDirs = false
        into(layout.buildDirectory.dir("ink-native"))
    }
    android.testOptions.unitTests.isIncludeAndroidResources = true
    android.testOptions.unitTests.all {
        it.systemProperty("roborazzi.test.record", "true")
        it.dependsOn(writeRobolectricDeps)
        it.dependsOn(unpackInkNative)
        it.systemProperty("java.library.path", layout.buildDirectory.dir("ink-native").get().asFile.absolutePath)
        it.systemProperty("robolectric-deps.properties", robolectricDeps.get().asFile.absolutePath)
        // A failed test says why in the log (the whole message and its causes), not only where.
        it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        // (2.27.1) Each test starts the whole app on the JVM, and Robolectric keeps a little of every
        // start: 60 in one JVM ran out of Gradle's 512 MB (the last ten upright pages failed with
        // OutOfMemoryError). More room, and (2.95.10) a fresh JVM for every test class. This counts
        // classes, not tests: at 15, every set of pages shared one JVM, whose pictures (kept outside
        // the heap) took it past 5 GB with the tablet's two sets in it.
        it.maxHeapSize = "3g"
        it.forkEvery = 1
    }
    dependencies {
        testImplementation("org.robolectric:robolectric:4.14.1")
        testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
        testImplementation(platform(libs.androidx.compose.bom))
        testImplementation(libs.androidx.ui.test.junit4)
        debugImplementation(libs.androidx.ui.test.manifest)
    }
}
