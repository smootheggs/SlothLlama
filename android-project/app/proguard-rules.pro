# LocalMind ProGuard / R8 Rules
# Keep Kotlinx Serialization generated serializers for model manifests, personas, and RAG metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class app.localmind.assistant.**$$serializer { *; }
-keepclassmembers class app.localmind.assistant.** {
    *** Companion;
}
-keepclasseswithmembers class app.localmind.assistant.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Google AI Edge / LiteRT-LM / MediaPipe JNI bindings
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class com.google.mediapipe.** { *; }
# (2.96) Its photo input, which isn't in the library and which the app never calls (photos go to llama.cpp).
-dontwarn com.google.mediapipe.framework.image.**

# Keep Room entities & DAOs
# (2.96) With its constructor: AGP 9's R8 no longer keeps one unless a rule says so.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Strip verbose debug logs in release builds to prevent accidental leakage
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}

# --- (2.17) For R8 (the trial build first) ---------------------------------------------------
# Optimise and shrink, but keep names: a crash's stack trace in Diagnostics stays readable, and
# nothing that finds a class or field by name can be broken by renaming.
-dontobfuscate

# Offline voice (sherpa-onnx): its native code reads the Kotlin config classes' fields by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Offline Wikipedia (libkiwix / libzim): native code holds handles in fields found by name.
-keep class org.kiwix.** { *; }

# MediaPipe's models are protobuf-lite messages, read through reflection on their fields.
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn com.google.protobuf.**

# PDF text (pdfbox-android): Bouncy Castle is left out on purpose, and JPEG 2000 is optional.
-dontwarn org.bouncycastle.**
-dontwarn com.gemalto.jp2.**
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }

# Annotations some libraries reference only at compile time.
-dontwarn org.jspecify.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**

# (2.21) Jetpack Ink reaches its native code by name. Its own consumer rules keep that; this is a
# backstop for the trial build's R8.
-keepclasseswithmembernames class androidx.ink.** { native <methods>; }

# (2.99.1) Looked up by name and signature in native code, and not covered by their libraries' own rules. Found by
# .github/scripts/r8_check.py, which compares the two APKs on every build.
-keep class androidx.hardware.SyncFenceV19 { *; }
-keep class androidx.ink.geometry.MutableVec { *; }
