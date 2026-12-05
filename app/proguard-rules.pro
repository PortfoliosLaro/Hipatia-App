# Reglas R8 / ProGuard para Hipatia

# WorkManager, Room y App Startup
-keep class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * implements androidx.startup.Initializer {
    <init>();
}

# Modelos Firestore (deserialización por reflexión mediante DocumentSnapshot.toObject)
-keepclassmembers class com.uncamporojo.hipatia.data.model.** {
    <init>(...);
    <fields>;
    <methods>;
}
-keep class com.uncamporojo.hipatia.data.model.** { *; }

# Firebase App Check (Play Integrity y Debug reflection)
-keep class com.google.firebase.appcheck.** { *; }

# Readium Kotlin Toolkit y Pdfium
-keep class org.readium.** { *; }
-dontwarn org.readium.**

# OkHttp / Jsoup
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.**
