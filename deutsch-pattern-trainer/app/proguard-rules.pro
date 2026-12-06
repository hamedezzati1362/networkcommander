# sherpa-onnx (offline Piper voices): its classes are created and read from native code (JNI)
-keep class com.k2fsa.sherpa.onnx.** { *; }
# app data classes stored with kotlinx.serialization / Room keep their generated serializers (rules ship with the libraries);
# keep the content model's names so error messages and backups stay readable
-keep class de.trainer.core.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontwarn org.slf4j.**
-dontwarn com.google.auto.value.AutoValue

# Conservative shrinking (no device to test the minified build on): only unused code is removed, nothing is renamed,
# and the libraries that work through reflection are kept whole.
-dontobfuscate
# Claude SDK: Jackson (de)serialises its request/response classes by reflection
-keep class com.anthropic.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class kotlin.Metadata { *; }
-keep class kotlin.reflect.** { *; }
# app data (Room entities, backup / settings / exam results serialised with kotlinx.serialization)
-keep class de.trainer.app.data.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn java.beans.**
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn java.lang.reflect.AnnotatedType
