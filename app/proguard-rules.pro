# Keep kotlinx.serialization models, companions, and generated serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.newnet.android.**$$serializer { *; }
-keep @kotlinx.serialization.Serializable class com.newnet.android.** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.newnet.android.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.newnet.android.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep OkHttp / Android runtime callbacks
-dontwarn okhttp3.**
-dontwarn okio.**
