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

## 2b. Biblioteca de 10 000 libros (emulador de CI, ejecución 46975284340)

`LibraryScaleTest`, Room en memoria, datos sintéticos.

| Operación | API 29 | API 35 |
|---|---|---|
| Insertar 10 000 libros (una transacción, con índice FTS) | 9 603 ms | 28 304 ms |
| Búsqueda FTS "ciudad" (769 resultados) | 51 ms | 202 ms |
| Búsqueda sin acentos "nunez" | 63 ms | 145 ms |
| Filtro combinado (terminados + favoritos + español, ordenado) | 7 ms | 12 ms |
| Consulta completa ordenada por autor (10 000 filas) | 416 ms | 973 ms |
| **Primera página paginada (60 libros), lo que ve la UI** | **34 ms** | **41 ms** |
| Edición masiva de 500 libros | 34 ms | 50 ms |

La interfaz siempre usa la consulta paginada (34 a 41 ms). La inserción masiva solo ocurre en esta prueba;
en uso real se importa libro por libro. La diferencia entre las dos APIs se debe a los emuladores de CI y
no refleja teléfonos reales.

## 2c. Apertura y memoria (emulador de CI, ejecución 47118617733, `StartupMemoryTest`)

| Medida | API 29 | API 35 |
|---|---|---|
| Tiempo hasta ver el logo (3 aperturas, ms) | 1015 · 744 · 1059 (mediana 1015) | 963 · 1572 · 1315 (mediana 1315) |
| "Displayed" informado por el sistema | 703 · 80 · 782 ms | 661 · 1124 · 760 ms |
| Memoria PSS en Inicio | 320 MB | 326 MB |
| PSS tras recorrer las cuatro secciones | 317 MB | 324 MB |
| Perfil automático elegido | Ahorro (1 hilo, 25 s de búfer) | Ahorro (1 hilo, 25 s de búfer) |

Son emuladores x86_64 de CI con poca RAM (por eso el perfil automático elige Ahorro), APK debug sin
optimizar y proceso de pruebas instrumentadas incluido en la PSS. Sirven para detectar regresiones entre
versiones; no son valores de un teléfono real. Recorrer las secciones no aumenta la memoria.

## 3. Tamaños de compilación (medidos el 2026-12-02)
| Artefacto | Tamaño | Nota |
|---|---|---|
| `app-arm64-v8a-debug.apk` | 70,2 MB | Debug sin minificar, incluye sherpa-onnx y ONNX Runtime |
| `app-armeabi-v7a-debug.apk` | 60,8 MB | |
| `app-x86_64-debug.apk` | 74,4 MB | Emuladores |
| `app-release.aab` (fase 1) | 40,4 MB | 3 ABIs; Google Play entrega a cada teléfono solo su ABI |
| `app-release.aab` (fase 2, con PdfBox y ML Kit) | 58,2 MB | Incluye 58 MB de mapa de ofuscación que no llega al usuario; en arm64 se instalan ~48 MB sin comprimir |
| Fase 0 (sin motor neuronal): `app-release.aab` | 3,2 MB | Referencia |

Las voces no van en el APK: se descargan a pedido (67 a 132 MB cada paquete).

## 4. Pendiente de medir
Tiempo de apertura en un teléfono real (en emulador: ver 2c), tiempo hasta la primera palabra en un teléfono, memoria pico (PSS)
por voz, batería y temperatura (hardware; ver 5.f) y biblioteca de 5.000 o más libros (fase 3).

## 5. Fase 9.1 — calentamiento con Supertonic M1 (2026-12-21)

Informe del propietario: Galaxy S23 FE con Supertonic 3 (narrador M1) se calienta a los pocos minutos, también con la
pantalla apagada y durante las pausas. **El problema no se da por resuelto hasta probarlo en ese teléfono.** Lo que
sigue son causas encontradas leyendo el código y mediciones en emuladores de CI, que no representan a un teléfono ARM.

### 5.a Causas encontradas (auditoría del código anterior a a33d25d)
| # | Causa | Efecto esperado |
|---|---|---|
| 1 | El productor de audio seguía sintetizando **en pausa** hasta llenar el búfer (25 s / 45 s / 120 s de audio según el perfil) | CPU al máximo en pausa |
| 2 | Sin histéresis: sondeaba cada 250 ms y sintetizaba una frase cada vez que se consumía una | El procesador nunca descansaba, ráfagas continuas |
| 3 | `numThreads` = núcleos/2 (4 en un S23 FE en Equilibrado) con la **espera activa** de ONNX Runtime encendida (sherpa-onnx 1.13.6 no la desactiva; verificado en `session.cc`) | Hilos girando sin trabajo útil entre operaciones |
| 4 | "Preparar todo el audio" (WorkManager) podía correr a la vez que la narración, sin descansos | Dos inferencias simultáneas |
| 5 | Posición escrita en Room cada 2 s; temporizador que recorría todo el libro cada segundo, también en pausa | Despertares constantes (menor) |
| 6 | Visualizador con FFT a la frecuencia de pantalla (hasta 120 Hz) y copia de PCM con la pantalla apagada | CPU de interfaz innecesaria |

### 5.b Cambios (a33d25d)
Gobernador de inferencia (`InferenceGovernor`, `SynthesisPolicy`, `ThermalMonitor`): en pausa no se sintetiza nada;
búfer con umbral alto (≥ 15 s) y bajo (40 % del alto, ≥ 10 s): al llegar al alto el productor duerme hasta que el audio
baja al umbral bajo; descansos reales entre frases según el estado térmico de Android (API 29+) y el margen térmico
(API 30+); hilos ≤ 2 en narración, 1 desde "moderado"; espera activa de ONNX Runtime **desactivada** (configuración
`SessionConfig.session.*.allow_spinning=0` vía el proveedor `cpu:<archivo>` de sherpa-onnx); una sola síntesis neuronal
a la vez (la preparación en segundo plano espera mientras se narra o si hace calor); posición en Room cada 30 s
(SharedPreferences cada 10 s); temporizador dormido en pausa; visualizador a ~30 fps y detenido con la pantalla apagada.
La voz, los 5 pasos de difusión de Supertonic y la frecuencia de muestreo **no cambian**: la naturalidad de M1 se conserva.

### 5.c Hilos y espera activa (CI 50709477900, `NeuralNarrationTest.c1`, M1, 32,6 s de audio)
`cpu_por_seg_audio` = segundos de CPU del proceso por segundo de audio generado (proporcional a la energía de cálculo).

| Hilos | Espera activa | API 29: RTF | API 29: CPU/s audio | API 35: RTF | API 35: CPU/s audio |
|---|---|---|---|---|---|
| 1 | sí | 0,436 | 0,432 | 0,394 | 0,392 |
| 1 | no | 0,441 | 0,433 | 0,398 | 0,394 |
| 2 | sí | 0,278 | 0,543 | 0,245 | 0,480 |
| 2 | no | 0,275 | 0,503 | 0,242 | 0,433 |
| 4 | sí | 0,767 | **1,500** | 0,595 | **1,166** |
| 4 | no | 0,295 | 0,537 | 0,250 | 0,449 |

Emuladores x86_64 de **2 núcleos**. Lectura: con más hilos que núcleos y espera activa (la situación más parecida a la
configuración anterior), el mismo audio costó **2,6 a 2,8 veces más CPU** y además salió más lento. Sin espera activa,
4 hilos cuestan casi lo mismo que 2. Un hilo es lo más eficiente (≈ 0,39–0,43 s de CPU por segundo de audio) y sigue
siendo 2,3–2,5 veces más rápido que el tiempo real; dos hilos generan más rápido a cambio de 10–25 % más CPU. Por eso
la narración usa como máximo 2 hilos (1 con calor moderado). En el S23 FE (8 núcleos) la proporción puede ser otra:
se debe confirmar con la prueba local de Voice Lab en el teléfono.

### 5.d Gobernador (CI 50709477900, `ThermalGovernorTest`, sintetizador contador, datos sintéticos)
| Medida | API 29 | API 35 |
|---|---|---|
| Síntesis hasta llenar el búfer (umbral alto 15 s) | 6 (17,3 s de audio) y descanso | 6 (17,2 s) y descanso |
| Síntesis durante 6 s de **pausa** | **0** | **0** |
| Al reanudar | sigue (7), 0 faltas de búfer | sigue (8), 0 faltas de búfer |
| Umbral bajo / estado térmico | 10 s / normal | 10 s / normal |

### 5.e Cuantización y aceleración
Se mantiene el paquete int8 de Supertonic (ya cuantizado); una cuantización más agresiva cambiaría la voz y la orden
es no reducir la naturalidad de M1. sherpa-onnx acepta los proveedores `nnapi` y `xnnpack` por nombre, pero no está
verificado que el ONNX Runtime incluido en el AAR los traiga, ni cómo se comportan con el modelo de difusión
(operaciones no soportadas vuelven a la CPU, con copias extra). No se activaron porque su efecto en consumo y
estabilidad solo se puede medir en el teléfono; quedan como experimento opcional para una fase posterior.

### 5.g Eficiencia de las voces (CI 50713620835, `VoiceEfficiencyTest`, la misma prueba local de Voice Lab)
Tres frases sintéticas por voz, 1 hilo (perfil Ahorro elegido por el emulador). `CPU/s` = segundos de CPU por segundo
de audio; memoria = aumento del heap nativo al cargar la voz. Categoría calculada con esas mediciones.

| Voz | API 29: RTF | CPU/s | API 35: RTF | CPU/s | Memoria | Modelo | Categoría | Inmediata |
|---|---|---|---|---|---|---|---|---|
| Piper claude | 0,108 | 0,107 | 0,163 | 0,162 | 200 MB | 77 MB | Ahorro energético | sí |
| Piper ald | 0,095 | 0,092 | 0,148 | 0,147 | 333 MB | 77 MB | Ahorro energético | sí |
| Piper miro | 0,104 | 0,103 | 0,159 | 0,157 | 201 MB | 77 MB | Ahorro energético | sí |
| Supertonic M1 | 0,375 | 0,371 | 0,571 | 0,566 | 254 MB | 138 MB | Equilibrada | sí |
| Piper daniela | 0,735 | 0,732 | 1,140 | 1,132 | 244 MB | 125 MB | Procesamiento intensivo | preparar |
| Kokoro Dora | 1,564 | 1,537 | 2,136 | 2,115 | 408 MB | 181 MB | Procesamiento intensivo | preparar |
| Voz del sistema | 0,031 | no medible | 0,028 | no medible | — | — | sin categoría | sí |

Estado térmico de los emuladores: normal en todo momento (no simulan temperatura). En emulador, M1 cuesta unas 3,5
veces más CPU por segundo de audio que las voces Piper rápidas; Daniela "high" y Kokoro no siguen el tiempo real con un
hilo. Los valores del teléfono serán otros: por eso Voice Lab mide en el propio teléfono y no muestra cifras de fábrica.

### 5.f Teléfono del propietario
**2026-12-21:** el propietario probó el APK de la fase 9.1 en su Galaxy S23 FE con M1 e informó "funciona muy bien" y
"ya no calienta" (narración, pausa y pantalla apagada). Es una confirmación de uso, no una medición: no hay
temperaturas ni consumo registrados. Sigue pendiente, si se quiere cuantificar:
Temperatura y batería reales con M1 durante 30 minutos de narración, en pausa y con la pantalla apagada; la prueba
"Medir en este teléfono" de Voice Lab (velocidad, CPU por segundo de audio, memoria) en el S23 FE.
