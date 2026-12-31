# ClearStep ProGuard / R8 keep rules — preserve ALL ML Kit OCR, Gson/Serialization, and Compose reflection targets

# 1. Bundled Offline ML Kit Text Recognition (fixes ComponentDiscovery Registrar instantiation!)
-keep class com.google.mlkit.** { *; }
-keep interface com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.odml.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# 2. Kotlinx Serialization models & Retrofit/OkHttp safety
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tensormind.clearstep.core.model.**$$serializer { *; }
-keepclassmembers class com.tensormind.clearstep.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.tensormind.clearstep.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.tensormind.clearstep.core.model.** { *; }

# 3. ZXing QR generation & OkHttp
-keep class com.google.zxing.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
