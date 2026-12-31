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

# Preserve line numbers for crash stack traces while keeping source filenames obfuscated
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room entities & database generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Keep model enums used with name-based persistence/serialization
-keep enum com.example.data.model.** { *; }
-keep enum com.example.data.phase*.** { *; }

# WorkManager workers instantiated via reflection
-keep class com.example.worker.** extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# OkHttp optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**

# Firebase / Credential Manager / Google Identity Services
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*
-dontwarn com.google.errorprone.annotations.**

