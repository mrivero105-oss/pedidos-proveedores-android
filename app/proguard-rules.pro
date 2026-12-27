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

# PDFBox-Android (conserva fuentes/encodings y lectura reflexiva, permite shrinking del resto)
-keep class com.tom_roush.pdfbox.pdmodel.** { *; }
-keep class com.tom_roush.pdfbox.cos.** { *; }
-keep class com.tom_roush.pdfbox.pdfparser.** { *; }
-keep class com.tom_roush.pdfbox.text.** { *; }
-keep class com.tom_roush.pdfbox.io.** { *; }
-keep class com.tom_roush.pdfbox.android.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# ML Kit OCR & Barcode Scanning + CameraX + WorkManager
-keep class com.google.mlkit.common.** { *; }
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class com.google.mlkit.vision.common.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class androidx.work.** { *; }

# Android Keystore / SQLite / FileProvider
-keep class androidx.core.content.FileProvider { *; }
