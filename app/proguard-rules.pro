# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.flowpilot.app.model.**$$serializer { *; }
-keepclassmembers class com.flowpilot.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.flowpilot.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
