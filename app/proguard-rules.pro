# Add project specific ProGuard / R8 rules here.
# Referenced by buildTypes.release in app/build.gradle.kts.

# Preserve stack trace metadata for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions,*Annotation*
-renamesourcefileattribute SourceFile

# =========================================================
# libmpv JNI bindings & native callbacks (critical for R8)
# =========================================================
-keep class dev.jdtech.mpv.** { *; }
-keep interface dev.jdtech.mpv.** { *; }
-keep class is.xyz.mpv.** { *; }
-keep interface is.xyz.mpv.** { *; }
-dontwarn is.xyz.mpv.**

# Keep native JNI method names and classes referenced from C/C++
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# =========================================================
# Android org.json & persisted enums / data models
# =========================================================
-keep class org.json.** { *; }

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Persisted DataStore / JSON models in RAIHANEX Player
-keep class com.example.core.data.DecoderMode { *; }
-keep class com.example.core.data.SubtitleBackgroundColor { *; }
-keep class com.example.core.data.SubtitleStyleSettings { *; }
-keep class com.example.core.data.AppSettings { *; }
-keep class com.example.feature.stream.PlaylistSourceType { *; }
-keep class com.example.feature.stream.PlaylistSource { *; }
-keep class com.example.feature.stream.StreamChannel { *; }

# =========================================================
# Safe conditional rules if Gson / Kotlinx Serialization are added later
# =========================================================
-dontwarn com.google.gson.**
-dontwarn kotlinx.serialization.**

-if class kotlinx.serialization.Serializable
-keep,allowobfuscation,allowshrinking @kotlinx.serialization.Serializable class * {
    static ** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep Coil image loader classes cleanly
-dontwarn coil.**
