# Keep Shizuku UserService and AIDL interfaces intact under R8
-keep class com.fpsmaster.ai.shizuku.CommandResult { *; }
-keep class com.fpsmaster.ai.shizuku.IShellUserService { *; }
-keep class com.fpsmaster.ai.shizuku.IShellUserService$** { *; }
-keep class com.fpsmaster.ai.system.shizuku.ShellUserService {
    public <init>();
    public <init>(android.content.Context);
    *;
}
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# Keep Kotlin serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keep,includedescriptorclasses class com.fpsmaster.ai.**$$serializer { *; }
-keepclassmembers class com.fpsmaster.ai.** {
    *** Companion;
}
-keepclasseswithmembers class com.fpsmaster.ai.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room generated classes and entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
