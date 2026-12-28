# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Preserve line number information and metadata for readable release stack traces and reflection.
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# WebView JavaScript interfaces (Chosic fallback & extractor bridges)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.ui.components.ChosicFallbackJsBridge { *; }
-keepclassmembers class com.example.online.ChosicPlaylistGenerator$* {
    @android.webkit.JavascriptInterface <methods>;
}

# Rules for NewPipeExtractor (Mozilla Rhino JS engine + service extractors)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-keep class org.schabi.newpipe.** { *; }
-dontwarn org.schabi.newpipe.**

# Room database generated implementations and schema annotations
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Media3 / Jellyfin FFmpeg decoder JNI callbacks
-keep class org.jellyfin.media3.** { *; }
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keepclasseswithmembernames class androidx.media3.** {
    native <methods>;
}

# android-youtube-player WebView bridge
-keep class com.pierfrancescosoffritti.androidyoutubeplayer.** { *; }
-dontwarn com.pierfrancescosoffritti.androidyoutubeplayer.**
