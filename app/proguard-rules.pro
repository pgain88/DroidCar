# Keep AIDL interfaces and Shizuku binder stubs
-keep class io.github.ezn24.droidcar.shizuku.** { *; }
-keep interface io.github.ezn24.droidcar.shizuku.** { *; }
-keep class * extends android.os.Binder { *; }
-keep class * implements android.os.IInterface { *; }
-keepclassmembers class ** {
    public static ** asInterface(android.os.IBinder);
}

# Shizuku API & provider reflection
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# BouncyCastle crypto providers & reflection
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**

# Protobuf-javalite & Android Auto protocol messages
-keep class com.google.protobuf.** { *; }
-keep class aap_protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
    <methods>;
}
-dontwarn com.google.protobuf.**

# Car App Library host / projection callbacks
-keep class androidx.car.app.** { *; }
-dontwarn androidx.car.app.**

# Keep BroadcastReceivers, Services, Activities declared in Manifest
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider

# Preserve source/line info for stack traces in private dev reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Suppress benign optional warnings from Haze / Compose / Kotlin
-dontwarn dev.chrisbanes.haze.**
-dontwarn org.jetbrains.annotations.**
