# Reglas de R8 para NewPipe Extractor
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**

# Rhino incluye rutas opcionales de Java de escritorio ausentes en Android.
# Coincide con los avisos ignorados por NewPipe; requiere pruebas en dispositivo.
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
