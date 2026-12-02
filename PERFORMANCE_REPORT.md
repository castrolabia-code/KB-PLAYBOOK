# Informe de rendimiento — KB-PLAYBOOK

Solo se registran valores medidos, con su comando y su entorno. **Todavía no hay mediciones en un
teléfono real**; las del emulador de CI son referenciales, porque un emulador x86_64 no representa a un
teléfono ARM.

## 1. Velocidad de síntesis por voz (RTF)

RTF = tiempo de síntesis / duración del audio. Menos de 1 significa más rápido que tiempo real; el
modo inmediato necesita RTF < 1 con margen.

### 1.a Servidor de desarrollo (x86_64, 2 hilos, sherpa-onnx 1.13.6 para Python) — 2026-12-02
Texto: 3 oraciones en español (≈ 12 a 17 s de audio). Script: `scripts/voice_samples.py` (incluye la carga del modelo por separado).

| Voz | Carga del modelo | Síntesis | Audio | **RTF** |
|---|---|---|---|---|
| Piper es_AR daniela (high) | 0,89 s | 4,50 s | 12,37 s | **0,364** |
| Piper es_MX claude (high) | 0,69 s | 0,81 s | 15,38 s | **0,052** |
| Piper es_MX ald (medium) | 0,59 s | 1,02 s | 17,45 s | **0,058** |
| Piper es_ES davefx (medium) | 0,59 s | 0,82 s | 13,74 s | **0,060** |
| Supertonic 3 int8 · 10 voces (5 pasos de difusión, 44,1 kHz) | 1 carga compartida | 1,78–2,25 s | 14,7–18,2 s | **0,110–0,124** |
| Piper es_ES miro (high) | — | — | 12,52 s | **0,050** |
| Kokoro int8 · Dora | 1,00 s | 12,85 s | 14,95 s | **0,860** |
| Kokoro int8 · Alex | 1,01 s | 13,64 s | 15,46 s | **0,882** |
| Kokoro int8 · Santa | 1,04 s | 13,99 s | 15,71 s | **0,891** |

Lectura: en CPU las voces Piper "medium" y "claude high" son de 15 a 20 veces más rápidas que el tiempo
real, con margen de sobra para narrar al instante en teléfonos modestos. Daniela "high" es unas 7 veces
más lenta que esas voces. Kokoro está cerca del tiempo real en este servidor y en un teléfono
probablemente sea más lenta que el tiempo real: queda para el **modo preparado** (generar antes de
escuchar) salvo en equipos potentes. A confirmar en dispositivos reales.

### 1.b Emulador de CI (x86_64, 2 núcleos, 1 hilo de inferencia) — ejecución 46958661839
Medido por `NeuralNarrationTest` (sin contar el primer segmento, que incluye la carga del modelo).

| Voz | API 35 | API 29 |
|---|---|---|
| Piper claude (high) | 0,173 | 0,191 |
| Supertonic 3 F1 | 0,397 | 0,397 |
| Supertonic 3 M1 | 0,401 | 0,397 |

Incluso en un emulador de 2 núcleos con un solo hilo, ambas familias generan audio entre 2,5 y 6 veces
más rápido que el tiempo real: la narración completa a 2,0× terminó con **0 faltas de búfer**.

### 1.c Dispositivos reales
Pendiente: requiere hardware. El laboratorio de narración muestra el RTF medido en vivo ("Velocidad de
síntesis"), así que la medición se puede leer directamente en el teléfono del propietario.

## 2. Motor de texto
| Prueba | Resultado | Entorno |
|---|---|---|
| Preparar un libro sintético de 1 075 195 caracteres (~500 páginas, 55 capítulos) | 13 200 segmentos en **89 ms**, sin perder ni agregar texto | JVM 21, servidor de desarrollo (`LongBookPlannerTest`) |

## 3. Tamaños de compilación (medidos el 2026-12-02)
| Artefacto | Tamaño | Nota |
|---|---|---|
| `app-arm64-v8a-debug.apk` | 70,2 MB | Debug sin minificar, incluye sherpa-onnx y ONNX Runtime |
| `app-armeabi-v7a-debug.apk` | 60,8 MB | |
| `app-x86_64-debug.apk` | 74,4 MB | Emuladores |
| `app-release.aab` | 40,4 MB | 3 ABIs; Google Play entrega a cada teléfono solo su ABI |
| Fase 0 (sin motor neuronal): `app-release.aab` | 3,2 MB | Referencia |

Las voces no van en el APK: se descargan a pedido (67 a 132 MB cada paquete).

## 4. Pendiente de medir
Tiempo de apertura (Macrobenchmark), tiempo hasta la primera palabra en un teléfono, memoria pico (PSS)
por voz, batería y temperatura (hardware) y biblioteca de 5.000 o más libros (fase 3).
