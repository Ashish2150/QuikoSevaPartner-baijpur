# QuikoSeva Partner - release shrinking rules.
# R8 full mode is on for release builds; these rules keep only what reflection needs.

# Keep line numbers for crash reports but hide the original source file name.
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# ---- kotlinx.serialization -------------------------------------------------
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.quikoseva.quikosevapartner.**$$serializer { *; }
-keepclassmembers class com.quikoseva.quikosevapartner.** {
    *** Companion;
}
-keepclasseswithmembers class com.quikoseva.quikosevapartner.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- Retrofit / OkHttp -----------------------------------------------------
-keepattributes Exceptions
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep,allowobfuscation,allowshrinking class retrofit2.Response

# OkHttp optional TLS providers are not shipped; silence the missing-class warnings.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ---- Hilt / Dagger ---------------------------------------------------------
-dontwarn dagger.hilt.internal.aggregatedroot.codegen._com_quikoseva_quikosevapartner_PartnerApplication

# ---- Logging: strip debug and verbose logging in release -------------------
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
