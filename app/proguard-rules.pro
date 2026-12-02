# Reglas R8 de KB-PLAYBOOK. Se amplían al incorporar bibliotecas nativas (sherpa-onnx, etc.).

# sherpa-onnx: el código nativo (JNI) crea y lee objetos de estas clases por reflexión.
-keep class com.k2fsa.sherpa.onnx.** { *; }
