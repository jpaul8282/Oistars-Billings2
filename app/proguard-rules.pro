# ==============================================================================
# Oistars Billings - Production ProGuard / R8 Configuration
# Targeted keep rules for Room, Firebase, OkHttp, Coroutines, and App Models
# ==============================================================================

# Preserve line numbers and file names for readable crash stack traces in production
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve annotations and generic signatures required for Room and Firebase deserialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# ------------------------------------------------------------------------------
# Room Database
# ------------------------------------------------------------------------------
-dontwarn androidx.room.paging.**
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class * extends androidx.room.Dao { *; }
-keep class * implements androidx.room.TypeConverter { *; }
-keep class * extends androidx.room.migration.Migration { *; }
-keep class **_Impl { *; }

# App Entities, Models, DAOs, and Repositories
-keep class com.example.data.local.** { *; }
-keep class com.example.data.model.** { *; }
-keep class com.oistars.billings.** { *; }
-keep class com.oistars.oistarsbillings2.** { *; }
-keep class com.example.ui.viewmodel.** { *; }

# ------------------------------------------------------------------------------
# Firebase (Firestore & Auth) — rely on AAR consumer rules + field mappings
# ------------------------------------------------------------------------------
-dontwarn com.google.firebase.**
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}

# ------------------------------------------------------------------------------
# OkHttp 3 & Okio
# ------------------------------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# ------------------------------------------------------------------------------
# Kotlin Coroutines & Flow
# ------------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# ------------------------------------------------------------------------------
# Release Log Stripping (Zero sensitive card/payout/IBAN log emissions)
# ------------------------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

