# Reglas R8 / ProGuard para Isaac Orders

# Conservar anotaciones y metadatos requeridos por kotlinx.serialization y Navigation 3
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

-keep,includedescriptorclasses class com.pedidos.proveedores.**$$serializer { *; }
-keepclassmembers class com.pedidos.proveedores.** {
    *** Companion;
}
-keepclasseswithmembers class com.pedidos.proveedores.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.pedidos.proveedores.*Route { *; }
-keep class com.pedidos.proveedores.*Route$* { *; }
-keep @kotlinx.serialization.Serializable class com.pedidos.proveedores.** { *; }

# PDFBox-Android utiliza reflexión sobre fuentes, encodings y modelos internos
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# ML Kit Text Recognition
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Android Keystore / SQLite / FileProvider
-keep class androidx.core.content.FileProvider { *; }
