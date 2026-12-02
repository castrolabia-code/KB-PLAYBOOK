# Reglas R8 de KB-PLAYBOOK. Se amplían al incorporar bibliotecas nativas (sherpa-onnx, etc.).

# sherpa-onnx: el código nativo (JNI) crea y lee objetos de estas clases por reflexión.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# PdfBox-Android: decodificador JPEG 2000 opcional (no incluido); las imágenes JPX se omiten.
-dontwarn com.gemalto.jp2.**
