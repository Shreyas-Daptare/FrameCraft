# FrameCraft R8 / ProGuard Rules (Apache-2.0, zero GMS)

# ─── kotlinx.serialization ───────────────────────────────────────────────────
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.framecraft.**$$serializer { *; }
-keepclassmembers class com.framecraft.** {
    *** Companion;
}
-keepclasseswithmembers class com.framecraft.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve Navigation 3 Serializable routes
-keep @kotlinx.serialization.Serializable class com.framecraft.camera.** { *; }
-keep @kotlinx.serialization.Serializable class com.framecraft.core.** { *; }

# ─── Room Database ───────────────────────────────────────────────────────────
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep class com.framecraft.core.editor.FrameCraftDatabase_Impl { *; }
-keep class com.framecraft.core.editor.SavedEditDao_Impl { *; }

# ─── Google Tink (Android Keystore + AEAD keysets) ───────────────────────────
-keep class com.google.crypto.tink.** { *; }
-keepclassmembers class com.google.crypto.tink.shaded.protobuf.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn java.lang.instrument.**

# ─── OkHttp 5.x optional platform integrations ───────────────────────────────
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ─── Preserve clean stack traces for crash triage ────────────────────────────
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
