-dontobfuscate
-dontoptimize
-dontwarn **
-ignorewarnings
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,SourceFile,LineNumberTable
# Gecko reaches into its Java half through JNI and reflection
-keep class org.mozilla.** { *; }
-keep class com.cidstech.** { *; }
-keep class org.yaml.snakeyaml.** { *; }
-keep class androidx.lifecycle.** { *; }
