# Keep Room entities, DAOs, and migrations
-keep class com.newnet.android.data.local.** { *; }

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

# Keep youtubedl-android (library + common + ffmpeg) and its reflection dependencies
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class org.apache.commons.compress.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.compress.**
-dontwarn java.beans.**

# Keep libtorrent4j JNI bindings and alert callbacks
-keep class org.libtorrent4j.** { *; }
-dontwarn org.libtorrent4j.**

# Keep OkHttp / Coil / Android runtime callbacks
-dontwarn okhttp3.**
-dontwarn okio.**
