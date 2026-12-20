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

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep OkHttp optional platform annotations clean during R8
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep DataStore & AndroidX core metadata
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class id.sarama.smartiot.model.** { *; }

# Keep BroadcastReceivers declared in AndroidManifest.xml
-keep class id.sarama.smartiot.data.DailyScheduleReceiver { *; }
-keep class id.sarama.smartiot.data.DailyScheduleBootReceiver { *; }
