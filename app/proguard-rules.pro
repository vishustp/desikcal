# DesiKcal ProGuard / R8 rules

# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.desikcal.app.**$$serializer { *; }
-keepclassmembers class com.desikcal.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.desikcal.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room entities/models reflected by name if needed
-keep class com.desikcal.app.domain.model.** { *; }
