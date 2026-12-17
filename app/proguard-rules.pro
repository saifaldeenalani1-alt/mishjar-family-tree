# Kotlinx serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.mishjar.familytree.**$$serializer { *; }
-keepclassmembers class com.mishjar.familytree.** { *** Companion; }
-keepclasseswithmembers class com.mishjar.familytree.** { kotlinx.serialization.KSerializer serializer(...); }
