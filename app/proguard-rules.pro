# Modèles de sauvegarde JSON (kotlinx.serialization)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.gantt.personal.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.gantt.personal.**$$serializer { *; }
-keepclassmembers class com.gantt.personal.** {
    *** Companion;
}
# Workers instanciés par réflexion
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
