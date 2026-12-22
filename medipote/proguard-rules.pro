# kotlinx.serialization ships its own R8 rules; these make sure the app's models keep
# their generated serializers whatever the library version.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.medipote.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.medipote.app.**$$serializer { *; }

# Keep R8 to shrinking and renaming. Its optimizer rewrites atomic field updaters (coroutines,
# Compose) into sun.misc.Unsafe calls that only run on real devices and can't be checked off-device;
# the code size saved isn't worth that risk for a medication reminder that must always open.
-dontoptimize

# Readable crash reports: keep file names and line numbers (mapped back with mapping.txt).
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Room creates its generated *_Impl databases by reflection (WorkManager's included): keep their
# no-arg constructor. R8 full mode doesn't keep constructors for a plain "-keep class".
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# WorkManager creates workers by class name (weekly automatic backup): keep their constructor.
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}

# What the phone and the watch say to each other (module medipote-sync).
-keepclassmembers @kotlinx.serialization.Serializable class com.medipote.sync.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.medipote.sync.**$$serializer { *; }

# ML Kit (text reading of the sleep screenshots, code scanner) finds its parts through registrars named only in the
# manifest (MlKitComponentDiscoveryService): without this R8 removes them and the reader fails with a NullPointerException.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.**.*Registrar { <init>(); }
-keep class com.google.mlkit.common.internal.MlKitComponentDiscoveryService { *; }
