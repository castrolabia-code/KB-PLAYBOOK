# Comparación de motores de voz — KB-PLAYBOOK

Estado: **investigación documental de la fase 0** (2026-12-02). Ningún número de rendimiento de este
documento se midió todavía: las columnas de rendimiento quedan **pendientes de medición** en la fase 1,
en emulador de CI y en dispositivos reales. No se inventan cifras.

## Candidatos

| Motor | Licencia del código | Fonemizador | Español | Ejecución en Android | Estado verificado |
|---|---|---|---|---|---|
| **TTS del sistema Android** (API `TextToSpeech`) | Depende del motor instalado; la app solo usa la API pública | Del motor | Sí, si el usuario tiene voces instaladas (p. ej. Speech Services by Google) | Nativo, sin dependencias | **Integrado** (`AndroidSystemTtsEngine`) y compilado. La prueba en emulador informa motores y voces reales. |
| **sherpa-onnx** (k2-fsa) | Apache-2.0 | espeak-ng (GPL-3.0) para modelos VITS/Piper/Kokoro multilingües | Sí, con voces Piper/VITS y Kokoro | AAR oficial en GitHub Releases (v1.13.6, ~49 MB con todas las ABIs). No se encontró en Maven Central. | Descarga del AAR verificada (HTTP 200). Sin integrar; ver D-001. |
| **Piper** (voces VITS) | `rhasspy/piper`: MIT, **archivado** (2025). `OHF-Voice/piper1-gpl`: **GPL-3.0** | espeak-ng | Hay voces es_ES, es_MX y es_AR (la licencia varía por voz) | Mediante sherpa-onnx u ONNX Runtime | Licencias por voz **pendientes de verificar** en cada MODEL_CARD. |
| **Kokoro-82M** | Pesos Apache-2.0; código de inferencia MIT | espeak-ng (GPL-3.0) para idiomas distintos del inglés | Soporte **parcial** según su ficha; pocas voces en español | Mediante sherpa-onnx (kokoro multi-lang) | Calidad del español sin evaluar; el modelo es más pesado que Piper "medium". |
| **ONNX Runtime** (Microsoft) | MIT | — (motor de inferencia) | — | `com.microsoft.onnxruntime:onnxruntime-android` 1.32.0 en Maven Central (verificado) | Útil para la opción C de D-001. |
| **Motores online** | Variable / pagos | — | Sí | Requieren red | **Excluidos por defecto** (§10 y §23): opcionales, voluntarios y sin costo variable ilimitado. |

## Criterios de selección y ponderación

| Criterio | Peso | Cómo se mide (fase 1) |
|---|---|---|
| Naturalidad en español latinoamericano | 30 % | Escucha ciega con frases sintéticas estándar (archivo de prueba propio) y puntuación MOS del propietario |
| Licencia compatible con la distribución prevista | 25 % | Licencia del código, del fonemizador y de cada voz (ver `MODEL_LICENSES.md`) |
| Factor de tiempo real (RTF) en equipos modestos | 20 % | `tiempo_síntesis / duración_audio` en emulador de CI (referencial) y en un equipo real de 3 a 4 GB |
| Memoria pico | 10 % | `Debug.getNativeHeapAllocatedSize` y PSS durante la síntesis |
| Tamaño de descarga por voz | 10 % | Bytes del paquete del modelo |
| Estabilidad y mantenimiento | 5 % | Actividad del repositorio, releases y problemas abiertos |

## Conclusión provisoria

1. **Base universal**: TTS del sistema Android. Ya integrado, sin costo de licencia; también es el
   respaldo cuando un dispositivo no alcanza tiempo real con un modelo neuronal.
2. **Neuronal recomendado**: sherpa-onnx + voces Piper (VITS) "medium" en español, por el mejor
   equilibrio conocido entre calidad, tamaño (~60 MB por voz) y velocidad en CPU. Se integra dentro
   de la app (D-001); el usuario solo elige y descarga voces en Voice Lab.
3. **Kokoro**: candidato secundario si su español resulta aceptable en la escucha ciega.
4. Clonación de voz (§11): fuera del alcance hasta la fase 8, como módulo experimental.

## Fuentes consultadas (2026-12-02)

- Página de releases de sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx/releases
- Piper GPL: https://github.com/OHF-Voice/piper1-gpl/releases
- Voces Piper: https://huggingface.co/rhasspy/piper-voices/tree/main/es
- Kokoro-82M: https://huggingface.co/hexgrad/Kokoro-82M
- Kokoro ONNX (soporte por idioma): https://huggingface.co/nvidia/kokoro-82M-onnx-opt
- Precedentes GPL en Android con sherpa-onnx y Piper: https://f-droid.org/en/packages/org.woheller69.ttsengine/
