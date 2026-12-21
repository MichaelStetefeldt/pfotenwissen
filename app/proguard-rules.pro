# kotlinx.serialization: keep generated serializers of the content model (core module).
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class io.github.michaelstetefeldt.pfotenwissen.core.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.michaelstetefeldt.pfotenwissen.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.michaelstetefeldt.pfotenwissen.core.**$$serializer { *; }
