# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Keep line numbers for crash debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Rules for NewPipeExtractor (Mozilla Rhino)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class org.schabi.newpipe.extractor.exceptions.** { *; }
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.schabi.newpipe.extractor.**
-dontwarn javax.script.**
-dontwarn java.lang.management.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature
-keep,allowobfuscation,allowshrinking class kotlinx.serialization.internal.** { *; }
-keepclassmembers class com.example.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.example.** { *; }

# Room entities & DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# WorkManager CoroutineWorker
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# OkHttp / Ktor
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-keepclassmembers class io.ktor.** { *; }

# InnerTubeX & QuackJS
-keep class com.metrolist.innertubex.models.** { *; }
-keep class com.metrolist.innertubex.pages.** { *; }
-keep class meow.nyx.quackjs.** { *; }
-dontwarn com.metrolist.innertubex.**
-dontwarn meow.nyx.quackjs.**

# Haze blur
-dontwarn dev.chrisbanes.haze.**

