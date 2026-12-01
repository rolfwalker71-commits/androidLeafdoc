# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ch.rolfwalker.leafdoc.**$$serializer { *; }
-keepclassmembers class ch.rolfwalker.leafdoc.** {
    *** Companion;
}
-dontwarn org.slf4j.**
-dontwarn com.gemalto.jp2.**
