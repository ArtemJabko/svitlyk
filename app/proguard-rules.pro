# ------------------------------------------------------------------------------
# Svitlyk R8 / ProGuard rules
# ------------------------------------------------------------------------------

# Keep annotations, inner classes, and generic signatures needed by serialization & Room
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# kotlinx.serialization (all provider DTOs & GitHub Releases update checker DTOs)
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class ua.rienquunreve.svitlyk.**$$serializer { *; }
-keepclassmembers class ua.rienquunreve.svitlyk.** { *** Companion; }
-keepclasseswithmembers class ua.rienquunreve.svitlyk.** { kotlinx.serialization.KSerializer serializer(...); }
-keep @kotlinx.serialization.Serializable class ua.rienquunreve.svitlyk.** { *; }

# Room entities, DAOs, database & generated *_Impl classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class ua.rienquunreve.svitlyk.data.db.** { *; }
-keep @androidx.room.Dao interface ua.rienquunreve.svitlyk.data.db.** { *; }
-keep class ua.rienquunreve.svitlyk.data.db.**_Impl { *; }
-keep class ua.rienquunreve.svitlyk.data.db.**_Impl$* { *; }

# WorkManager workers (instantiated reflectively by WorkManager)
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class ua.rienquunreve.svitlyk.sync.RefreshWorker { *; }

# Application, Activities, BroadcastReceivers, FileProvider & Glance Widgets
-keep class ua.rienquunreve.svitlyk.SvitlykApp { *; }
-keep class ua.rienquunreve.svitlyk.MainActivity { *; }
-keep class ua.rienquunreve.svitlyk.notify.WakeUpReceiver { *; }
-keep class ua.rienquunreve.svitlyk.notify.SystemEventsReceiver { *; }
-keep class ua.rienquunreve.svitlyk.widget.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class androidx.core.content.FileProvider { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
