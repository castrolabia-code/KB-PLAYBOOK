# Registro de decisiones — KB-PLAYBOOK

Cada decisión relevante queda registrada con contexto, alternativas y estado. Las marcadas como
**PENDIENTE DEL PROPIETARIO** no se resuelven en silencio: el trabajo continúa por caminos que no las prejuzgan.

---

## D-001 · Licencia de la cadena neuronal de voz (espeak-ng, GPL-3.0) — **ORIENTACIÓN DEFINIDA; LICENCIA DE PUBLICACIÓN PENDIENTE**

**Indicación del propietario (2026-12-02):** "quiero que para el usuario sea lo mejor posible, de la
mejor calidad, y que no tenga que andar haciendo cosas raras que no entienda".

**Resolución técnica.** Se descarta la opción B (dos apps), porque obliga al usuario a instalar y
configurar un segundo motor. El motor neuronal se integra **dentro de KB-PLAYBOOK**: una sola app, voces
descargables desde Voice Lab con un toque y la mejor calidad disponible (sherpa-onnx + voces VITS/Piper,
más Kokoro si supera la escucha ciega). Hoy sherpa-onnx usa espeak-ng internamente. Si se elige la opción C, el fonemizador propio se
integra detrás de la interfaz `TtsEngine` sin cambiar la UI ni el reproductor.

**Queda pendiente del propietario, antes de la primera publicación (fase 10):** publicar como
**código abierto GPL-3.0** (opción A: sin trabajo extra; la app se puede vender igual) o mantenerla
**cerrada** reemplazando espeak-ng por un fonemizador propio (opción C: trabajo adicional y validación
de calidad). Mientras no haya publicación, las compilaciones de desarrollo no obligan a nada.

Nota: el repositorio `castrolabia-code/kb-playbook` es hoy **público** en GitHub.

### Análisis original

**Contexto.** Todas las vías neuronales locales evaluadas que producen español (voces Piper/VITS y
Kokoro ejecutadas con sherpa-onnx, o con Piper directamente) convierten texto en fonemas con
**espeak-ng**, licenciado **GPL-3.0**. sherpa-onnx (Apache-2.0) incluye espeak-ng en su biblioteca nativa
para esos modelos. Piper movió su desarrollo a `OHF-Voice/piper1-gpl` y cambió su licencia a GPL-3.0;
el repositorio MIT original `rhasspy/piper` quedó archivado en 2025. Distribuir un APK que enlaza
espeak-ng implica, en la interpretación habitual, distribuir la app completa bajo GPL-3.0 con su código
fuente. Esto no impide venderla, pero cualquiera podría recompilarla gratis.

**Alternativas.**

| Opción | Descripción | Ventajas | Costos y riesgos |
|---|---|---|---|
| **A** | Publicar KB-PLAYBOOK completa como GPL-3.0 (código abierto) e integrar sherpa-onnx dentro de la app. | Lo más simple técnicamente; un único APK; síntesis PCM en proceso (visualizadores y caché directos). | El código de la app queda abierto. El modelo PRO pierde exclusividad: se puede vender, pero no impedir compilaciones libres. |
| **B** (recomendada) | App principal propietaria. Motor neuronal en una **app separada y abierta (GPL-3.0)**, "KB Voice Engine", que se registra como servicio TTS estándar de Android. KB-PLAYBOOK la usa mediante la API pública `TextToSpeech`, sin enlazar código GPL. | Mantiene la app principal cerrada. El motor también sirve a otras apps. `synthesizeToFile` entrega audio PCM/WAV, suficiente para la caché, los visualizadores reales y la exportación MP3. | Dos apps para publicar y mantener; el usuario instala el motor aparte (la app lo guía). Más latencia que en proceso, que el búfer compensa. Conviene una revisión legal antes de publicar. |
| **C** | App propietaria con un **fonemizador propio para español** (escrito desde cero, sin GPL) que alimente modelos VITS/Piper mediante ONNX Runtime (MIT). | Todo en un APK y sin GPL. | Mucho trabajo y riesgo de calidad: los modelos se entrenaron con la salida exacta de espeak-ng y cualquier diferencia degrada la pronunciación. Cubriría solo español al principio. |

**Recomendación.** B como camino comercial principal; C como línea de investigación a largo plazo para
el español. A solo si el propietario prefiere publicar el proyecto como código abierto.

**Mientras tanto.** La interfaz `TtsEngine` ya abstrae el motor. La fase 1 avanza con el motor del
sistema Android (sin problema de licencia). La integración neuronal se prototipa en un módulo
experimental, aislado y excluido del build de release, para medir el factor de tiempo real (RTF) sin
comprometer la licencia de la app hasta que el propietario decida.

---

## D-002 · Versiones de la cadena de herramientas

- **Gradle 8.14.3, AGP 8.13.2, Kotlin 2.3.21, Compose BOM 2026.06.01 (Compose 1.11.4, Material3 1.4.0), compileSdk/targetSdk 36, minSdk 29.**
- Se probó la BOM 2026.09.00: exige AGP ≥ 9.1 y compileSdk 37. La migración a AGP 9 (Kotlin integrado, nuevo DSL) se hará en una fase dedicada, con CI verde, y no mezclada con trabajo funcional.
- Política: versiones estables con al menos dos semanas de publicación, verificadas contra Google Maven y Maven Central. Lint no avisa de versiones nuevas (`lint.xml`); las actualizaciones se hacen a propósito y se registran aquí.

## D-003 · Modularización inicial reducida

Se crean solo los módulos que hoy tienen código real: `app`, `core-model`, `core-design`, `engine-text`,
`engine-tts`. Los demás de la propuesta (§24) se agregan cuando su fase los necesite, para evitar
módulos vacíos. Las reglas de dependencia están en `ARCHITECTURE.md`.

## D-004 · Posición de lectura textual

`TextPosition(chapterIndex, segmentIndex, charOffset)` es la posición canónica. El tiempo de audio es
derivado y nunca la fuente de verdad para documentos sintetizados. El segmentador es determinista, para
que las claves de la caché de audio sean estables.

## D-005 · Sin copia de seguridad automática de Android

`allowBackup=false` y reglas de extracción que excluyen todo. Los respaldos serán explícitos y
controlados por el usuario (fase 7), para no subir a la nube datos de lectura sin consentimiento.

## D-006 · Tipografía provisoria

Hasta la fase 4 se usan las familias del sistema (Serif para títulos, Sans para el cuerpo), sin incluir
fuentes externas. La fuente de marca se elegirá entre fuentes con licencia OFL verificada.

## D-007 · Fase 0 incluye una pantalla funcional mínima

Para no mostrar "botones falsos", la única pantalla de la fase 0 es un **diagnóstico real de narración**:
lista los motores TTS instalados, sus voces, segmenta texto con `engine-text` y lo narra con resaltado
del segmento actual. Las cinco secciones (Home, Library, Player, Voice Lab, Settings) aparecerán cuando
tengan función real.

## D-008 · Catálogo de voces y licencias de los modelos (2026-12-02)

Las voces Piper en español disponibles (daniela, ald, davefx y sharvard) se ajustaron a partir de la voz
inglesa `lessac`, entrenada con un corpus de licencia **no comercial** (Blizzard 2013). La voz claude no
documenta su modelo base. Kokoro-82M (Apache-2.0) es la única opción en español verificada para uso
comercial, pero en CPU es unas 15 veces más lenta que Piper.

**Decisión.** El catálogo de desarrollo incluye las 7 voces (4 Piper y 3 Kokoro) para evaluarlas por
calidad, y cada una muestra su estado de licencia en la app. Antes de publicar, el catálogo comercial se
limita a voces con uso comercial permitido o a voces reentrenadas desde una base libre (posible tarea
de la fase 8). El catálogo es declarativo (`VoiceCatalog`), así que cambiarlo no toca el motor.

## D-009 · Velocidad de lectura en el reproductor

La velocidad elegida por el usuario se aplica en el reproductor (Media3, con conservación de tono) y no
en la síntesis. Cambiarla es instantáneo y **no invalida la caché**. El tono (solo en el motor del
sistema) y las pausas sí forman parte de la clave de caché.

## D-010 · sherpa-onnx desde GitHub Releases

sherpa-onnx no está publicado en Maven Central. El AAR oficial v1.13.6 se descarga en la configuración
de Gradle, se verifica con SHA-256 fijo (`0012d9a2…1698`) y se guarda en `third_party/` (excluido de git).
La app lo empaqueta como dependencia de archivo. Se excluye la ABI x86 de 32 bits.

## D-011 · APK por arquitectura

Los APK de prueba se generan separados por ABI (arm64-v8a, armeabi-v7a y x86_64) para que pesen menos.
El AAB se genera en una invocación de Gradle separada, porque AGP no admite splits junto con el bundle.

## D-012 · Voces preferidas por el propietario (2026-12-02)

Tras escuchar muestras reales, el propietario eligió a **Daniela (es-AR)** como la más natural y pidió
"varias voces así de naturales". Luego, al escuchar Supertonic 3 y Miro, respondió "me gustan todas".

- Daniela queda como **voz predeterminada** (`VoiceCatalog.DEFAULT_VOICE_ID`), marcada como recomendada en Voice Lab.
- Se agregan **Supertonic 3** (10 estilos en un paquete de 129 MB, OpenRAIL-M, sin espeak-ng y RTF ≈ 0,12 en servidor) y **Miro** (es-ES, CC BY-NC-SA).
- Los nombres visibles son los del modelo (F1–F5, M1–M5): no se inventan identidades ni acentos.
- Nota para la publicación: Daniela y Miro no son aptas para uso comercial (D-008). Para la versión
  comercial, Supertonic 3 es la mejor alternativa natural verificada. Queda pendiente evaluar un
  reentrenamiento de una voz argentina sobre una base con licencia libre (fase 8).

## D-013 · OCR con ML Kit Text Recognition (2026-12-02)

**Evaluado:** ML Kit Text Recognition v2 (modelo latino integrado) frente a Tesseract (tesseract4android).
**Elegido:** ML Kit 16.0.1, integrado en el APK y sin conexión. Tesseract para Android solo se publica en
JitPack, que no está en los repositorios aprobados del proyecto, y además requiere descargar datos
entrenados por idioma. ML Kit es gratuito, también para uso comercial, pero **no es código abierto**
(términos de Google ML Kit). Agrega unos 11 MB por ABI.
**Pendiente (fase 9):** evaluar entregar el OCR como módulo bajo demanda (Play Feature Delivery) para
reducir el tamaño base.

## D-014 · Librerías de documentos (2026-12-02)

- **jsoup 1.23.2 (MIT)** para HTML y XHTML de EPUB y FB2: su parser XML no resuelve entidades externas (XXE).
- **PdfBox-Android 2.0.27.0 (Apache-2.0)** para texto de PDF. Su dependencia BouncyCastle 1.72 tiene CVE
  conocidos: se fuerza **1.86** con restricciones de Gradle.
- Sin Readium por ahora: el lector EPUB propio (container → OPF → spine → nav/NCX) cubre la narración con
  menos dependencias. Readium se reconsiderará si se agrega un lector visual completo (modo estudio, fase 6).
- **DRM:** EPUB con `rights.xml`, `license.lcpl` o contenido cifrado, y PDF con contraseña de apertura,
  se rechazan con un mensaje claro. **No se intenta eludir ninguna protección.**

## D-015 · Biblioteca administrada mínima en la fase 2

Hasta la base de datos de la fase 3, cada libro importado se guarda en `filesDir/library/<sha256>/`
(copia del original, capítulos procesados, portada y manifiesto). El SHA-256 del contenido detecta
duplicados. Quitar un libro borra solo la copia de la app y su audio: el archivo del usuario nunca se
modifica ni se borra.

## D-016 · Fuentes del Cover Finder y sus términos (2026-12-02)

- **Open Library** (Internet Archive) es la fuente principal: datos CC0 y portadas de libre acceso que
  se pueden guardar para verlas sin conexión. Se usa en los modos automático, manual y masivo, con una
  pausa de 1,2 s entre libros en el masivo y un User-Agent genérico de la app (sin datos personales).
- **Google Books** solo en la búsqueda manual que inicia el usuario, con la atribución "Google Books". Sus
  términos limitan el almacenamiento de contenido, así que la portada no se guarda automáticamente; solo
  si el usuario elige ese resultado para su copia personal.
- **Privacidad:** se envían solo título, autores, ISBN o idioma, nunca el contenido. El modo automático
  al importar requiere consentimiento explícito (tarjeta "Portadas y datos automáticos").
- Las ediciones manuales del usuario (campos bloqueados) nunca se sobrescriben.

## D-017 · Base de datos (2026-12-02)

Room 2.8.4 con KSP 2.3.13 y Paging 3.3.6. Los esquemas se exportan a `core-database/schemas/` y las
migraciones se prueban con `MigrationTestHelper` (v1→v2 automática). La búsqueda usa FTS4 con el
tokenizador unicode61, que ignora acentos. Las consultas dinámicas siempre usan parámetros enlazados.

## D-018 · Modos de almacenamiento (2026-12-02)

- **Por defecto, copia administrada** de los documentos: el original nunca se modifica y la app sigue
  funcionando aunque el usuario mueva o borre su archivo.
- **"Mantener archivos en su lugar"** (modo referencia, elegible por el usuario): no ocupa espacio extra.
  Se toma un permiso persistente de lectura; si el archivo desaparece, se marca "No disponible" y se puede
  revincular solo si el contenido es idéntico (mismo SHA-256).
- **Audiolibros:** en modo automático se mantienen en su lugar cuando hay permiso persistente (pesan mucho);
  si el archivo llega por "Compartir" (permiso temporal), se copia.

## D-019 · Arquitectura de reproducción y visualizadores (2026-12-03)

- **PlaybackManager** a nivel de aplicación es el único dueño de la reproducción: el mini reproductor
  sigue al cambiar de pantalla y la fase 5 lo envolverá en un `MediaSessionService`.
- **Visualizadores con audio real:** un `TeeAudioProcessor` de Media3 deriva el PCM que se reproduce
  (voz sintetizada o audiolibro) hacia un buffer circular; la FFT (`core-audio`) calcula espectro,
  forma de onda y nivel. No usa micrófono ni la API `Visualizer` (que pediría el permiso RECORD_AUDIO).
  La derivación solo se activa con el visualizador en pantalla y reproduciendo; sin audio, todo cae a cero.

## D-020 · Tipografía de marca (2026-12-03; reemplaza D-006)

**Cormorant Garamond** (títulos) e **Inter** (texto), ambas bajo **SIL Open Font License 1.1**, que
permite incluirlas en una app comercial. Se toman los TTF del paquete npm `@expo-google-fonts` (copia
fiel de Google Fonts, MIT + OFL), porque el repositorio `google/fonts` no es accesible desde el entorno
de desarrollo. Las licencias se distribuyen en `core-design/src/main/assets/licenses/`. Se incluyen 5
pesos, unos 2,4 MB.

## D-021 · Diagnóstico de narración retirado de la interfaz (2026-12-03)

El laboratorio de la fase 1 se reemplaza por **Voice Lab** (gestión y vista previa de voces) y por el
reproductor definitivo. Las métricas de RTF siguen medidas en las pruebas instrumentadas de CI.

## D-022 · Reproducción en segundo plano (2026-12-03)

- **Un único ExoPlayer** compartido por la voz sintetizada y los audiolibros, envuelto en una sesión de
  Media3 dentro de `PlaybackService` (`MediaSessionService`, tipo `mediaPlayback`).
- **Controles del sistema traducidos a acciones de audiolibro** (`AudiobookPlayer`, un `ForwardingPlayer`):
  siguiente/anterior → capítulo; avanzar/retroceder → saltos de Ajustes; Play sin sesión → retoma el
  último libro en "Escuchando" (p. ej. tras reiniciar el teléfono, desde un auricular).
- **Interrupciones:** foco de audio con contenido de tipo voz. ExoPlayer pausa (en lugar de bajar el
  volumen) en llamadas y avisos del GPS, y reanuda al recuperar el foco. Pausa al desconectar auriculares.
- El servicio se exporta, como cualquier reproductor multimedia (notificación, Bluetooth, auto); la
  sesión decide qué controladores acepta.
- Pendiente (fase 6): `MediaLibraryService` con biblioteca navegable para Android Auto y retoma de
  reproducción del sistema (`onPlaybackResumption`).

## D-023 · Modos de escucha y Android Auto (2026-12-03)

- **Modos como disposiciones del reproductor** (no pantallas aparte): Normal, Auto, Caminata, Descanso,
  Estudio e Inmersivo. El modo es un ajuste persistente (`Settings.listeningMode`) y se cambia desde el
  chip "Modo" del reproductor; la reproducción no se interrumpe al cambiarlo.
- **Auto:** negro y blanco fijo con dorado, botones de 30 a 55 % del ancho, sin visualizador ni
  animaciones; pantalla encendida opcional. La interacción en marcha debe ir por el volante o Android Auto.
- **Caminata:** sin visualizador (ahorro); reanudación al reconectar auriculares solo si la pausa la causó
  la desconexión (`AudioDeviceCallback`), nunca si pausó el usuario.
- **Descanso:** temporizador a mano y brillo de la ventana reducido mientras se ve la pantalla. Los sonidos
  ambientales quedan para la fase 7.
- **Estudio:** texto del capítulo sincronizado con el fragmento actual, tocar para saltar, repetir
  fragmento (`REPEAT_MODE_ONE`), notas (marcadores con texto propio) y búsqueda en todo el libro sin
  acentos. Solo para libros narrados con voz (los audiolibros no tienen texto).
- **Inmersivo:** portada desenfocada de fondo (Android 12+; en 10 y 11 solo oscurecida), visualizador
  grande y controles que se ocultan al tocar.
- **Android Auto:** `PlaybackService` pasa a `MediaLibraryService` con árbol Continuar · Biblioteca ·
  Favoritos · Recientes · Colecciones (100 elementos por lista), búsqueda por voz y retoma del sistema
  (`onPlaybackResumption`). **Solo el sistema, Android Auto/Automotive y la propia app pueden navegar la
  biblioteca**; otras apps pueden controlar la reproducción pero no listar títulos (privacidad).
- **Tablets (≥ 600 dp):** navegación lateral (`NavigationRail`) y ancho de lectura máximo de 760 dp en
  Ajustes y Voice Lab; el reproductor ya usaba dos columnas en horizontal.

## D-024 · Exportación de audio en M4A (AAC); MP3 **PENDIENTE DEL PROPIETARIO** (2026-12-03)

La especificación pide MP3 con un codificador de licencia apta para venta. Android no trae codificador MP3 y
los disponibles (LAME, Shine) son **LGPL**: se pueden usar en una app comercial cerrada solo como biblioteca
dinámica (.so) que el usuario pueda reemplazar, con su aviso de licencia, y requieren compilar con el NDK.
Mientras el propietario decide, la exportación usa **AAC en contenedor M4A** con el codificador del propio
Android (MediaCodec): sin dependencias, calidad igual o mejor que MP3 al mismo bitrate y compatible con
teléfonos, computadoras y la mayoría de los equipos de auto actuales. Metadatos estilo iTunes (título,
autor, álbum, género, pista, portada, narrador) escritos por la app (`Mp4Tags`).
- **Opción A:** quedarse con M4A.
- **Opción B:** agregar MP3 con LAME (LGPL-2.0) como .so dinámico; unos 300 KB por arquitectura.

## D-025 · Sonidos ambientales por síntesis (2026-12-03)

Los nueve sonidos (lluvia, bosque, océano, viento, chimenea, río, noche, ruido blanco y rosa) se **generan
en el teléfono** (`AmbientGenerator`), sin grabaciones: no hay licencias de terceros, no ocupan espacio, no
tienen cortes de bucle y son deterministas para las pruebas. Nivelados a −18 dBFS de media. Desactivados por
defecto, con volumen propio; suenan solo mientras suena la narración.

## D-026 · Respaldos (2026-12-03)

ZIP con `manifest.json`, `data.json` (tablas de la base y preferencias del usuario) y, opcionalmente, los
archivos de los libros copiados y las portadas. Contraseña opcional: PBKDF2-HMAC-SHA256 (210 000 iteraciones)
y AES-256-GCM por bloques de 1 MiB (detecta alteraciones, reordenamiento y truncado sin cargar todo en
memoria). Restauración **combinada y selectiva**: no borra nada local; el progreso solo se reemplaza si el
del respaldo es más reciente; etiquetas, colecciones y listas se emparejan por nombre. No se guardan voces
ni la caché de audio. Google Drive se usa a través del selector de archivos del sistema, sin integración propia.

## D-027 · Órdenes de voz (2026-12-03)

Micrófono que se toca para hablar (nunca escucha en segundo plano), permiso `RECORD_AUDIO` pedido en el
momento. Reconocimiento **en el teléfono** cuando Android lo ofrece (12+); si no, el reconocimiento en línea
del sistema solo con consentimiento explícito (desactivado por defecto). El intérprete de órdenes es local.

## D-028 · Estadísticas y listas (2026-12-03)

- Estadísticas con el **tiempo real sonando** (no el estimado), por libro y día, guardadas cada minuto.
  Se conservan si se quita el libro (copia del título). Base de datos versión 3 (migración automática 2→3).
- Listas manuales (orden propio) e **inteligentes** (filtro de la Biblioteca guardado, se recalcula cada vez).
  "Escuchar en orden" encadena los libros; un libro ya terminado vuelve a empezar dentro de una lista.

## D-029 · KB Smart Recap extractivo y local (2026-12-03)

Módulo `engine-summarization` (Kotlin puro, sin dependencias): TextRank sobre similitud TF-IDF con selección MMR.
Elige **frases textuales** del libro; no genera texto, así que no puede inventar hechos ni personajes. Por defecto
resume **solo lo escuchado** (sin spoilers por construcción); "Capítulo completo" avisa que adelanta contenido.
Cada frase lleva al punto del libro. Al retomar un libro después de 3 días o más, el reproductor ofrece el
resumen. "Escuchar resumen y seguir" lo narra con la voz del libro y vuelve a la posición guardada.
Resúmenes generativos (locales u online) quedan para evaluar: ninguno se activa sin decisión del propietario.

## D-030 · KB My Voice: viabilidad, modelo y publicación (2026-12-03) — publicación **PENDIENTE DEL PROPIETARIO**

Hallazgos verificados:
- El motor ya integrado (sherpa-onnx 1.13.6) incluye **Pocket TTS** (Kyutai): clonación con unos segundos de
  audio de referencia, sin transcribir la muestra (`GenerationConfig.referenceAudio`), en CPU.
- Licencia de los pesos: **CC-BY-4.0** (uso comercial con atribución; corrección registrada en el CHANGELOG de
  sherpa-onnx, #4250). Kyutai pide no clonar voces sin consentimiento.
- El modelo listo para sherpa-onnx (`sherpa-onnx-pocket-tts-int8-2026-01-26`, 98 MB) es **solo inglés**.
  Kyutai publicó español, pero hay que convertirlo a ONNX nosotros (script público `pocket-tts-onnx-export`)
  y descargar los pesos exige aceptar sus términos en Hugging Face con una cuenta.
- Rendimiento en teléfonos con Android 10 y 4 GB: sin medir.

Propuesta (requiere al propietario): crear una cuenta de Hugging Face, aceptar los términos de Kyutai y guardar
un token como secreto de GitHub Actions; un job de CI exporta el modelo español, lo verifica y lo publica como
paquete descargable con SHA-256. Recién entonces se construye la pantalla (grabación con consentimiento,
control de ruido, perfil, vista previa, borrado). Hasta entonces, My Voice no aparece en la app.

**Laboratorio (03/12, ejecución 47017749676, código oficial de Kyutai en CPU de GitHub, 4 hilos):** el propietario
habilitó `HF_TOKEN`. Modelo `spanish` (109,5 M parámetros): RTF 0,34 clonando "lola" y "alba" (voz grabada en inglés).
Modelo `spanish_24l` (336,1 M, vista previa de Kyutai): RTF 0,95. Muestras enviadas al propietario para juzgar.
Para el motor de la app falta: convertir el tokenizador `tokenizer.json` al formato de sherpa-onnx y exportar el
codificador incluyendo el marcador `bos_before_voice` (el motor no lo agrega). En teléfonos se espera más lento que en
CI: el estándar es el candidato.

**Elección y conversión (03/12).** Tras escuchar las muestras, el propietario pidió seguir ("excelente, sigue"), pero
no eligió entre los dos tamaños: se tomó el **estándar** (109,5 M), porque el de 24 capas ya iba casi en tiempo real
en CI y en un teléfono sería más lento. Si el propietario prefiere el grande, se cambia sin tocar la app.
Conversión en CI (`myvoice-export.yml`, ejecución 47076865031):
- Carga estricta de los 213 tensores del modelo español en la copia del exportador (Mimi v2: se adaptan la salida
  del downsample a 32 canales y la proyección de voz 1024×32).
- El ONNX coincide con el código oficial de Kyutai: condicionador de texto y codificador+BOS con diferencia
  relativa máxima de 5×10⁻⁷ (forma 1×126×1024 en ambos).
- Los tokens de sherpa-onnx son idénticos al tokenizador oficial en 5 frases de prueba (acentos, ñ, ü, números, ¿?¡!).
- sherpa-onnx 1.13.6 int8 en CPU de CI (4 hilos): RTF 1,15–1,17 (PyTorch fp32 en la misma máquina: 0,37). **En
  teléfonos falta medir**; puede no alcanzar tiempo real y entonces la narración depende de lo pregenerado.
- Hallazgo (KI-041): la traza ONNX congela la longitud del codificador de voz. Se exporta para **10 s exactos** y la
  app guarda exactamente 10 s de la grabación.

**Publicación (pendiente del propietario).** El paquete `kb-myvoice-es.tar.bz2` (determinista, con README de
atribución y SHA-256) se genera en CI como artefacto, pero la app solo descarga de URL HTTPS fijadas en el catálogo
con su SHA-256. Publicarlo exige decidir:
1. Dónde: una release de este repositorio (es público, así que el archivo queda público) u otro alojamiento.
2. Si los términos de acceso de Kyutai en Hugging Face (aceptados con la cuenta del propietario) permiten
   redistribuir los pesos convertidos además de la atribución CC-BY-4.0. Debe revisarlo el propietario.
Hasta entonces la app muestra "el modelo todavía no está disponible": se puede grabar, revisar, guardar y borrar la
muestra, pero no hay botones de escuchar ni usar.

**Opinión del propietario (03/12):** tras recibir la app, el modelo y las muestras, respondió "perfecto, se escucha muy
bien". Queda registrado como aprobación de la calidad del modelo estándar; no es la aceptación de la fase 8 ni la decisión
sobre la publicación.

## D-031 · Voz para los diálogos (2026-12-03)

Contexto: la especificación (§10) pide voces distintas para narrador y diálogos "con reglas por signos de diálogo
cuando sean fiables". El motor mantiene un único modelo cargado (D-001: memoria en equipos de 4 GB).

Decisión:
- La voz de diálogos debe ser **del mismo paquete** que la del narrador: cambiar de voz es cambiar de hablante dentro
  del modelo ya cargado (sin recargas) y ambas tienen la misma frecuencia de muestreo. Piper (una voz por paquete) y
  Mi voz no ofrecen esta opción; Supertonic (10 estilos) y Kokoro (3 voces) sí.
- Reglas: raya al inicio del párrafo (cada raya alterna diálogo e inciso) y comillas « » “ ” balanceadas en el
  párrafo. Las comillas rectas se ignoran por ambiguas. Si no hay diálogo, el segmento se sintetiza igual que antes.
- La síntesis sigue siendo por segmento (los tramos se unen en un archivo con 120 ms entre voces): no cambian
  `TextPosition`, Smart Resume ni la caché; la voz de diálogos entra en la clave de caché.
- Desactivada por defecto ("Misma voz").


## D-032 · Voz argentina masculina (2026-12-03) — **POSPUESTA por el propietario**

Pedido: una voz de hombre con acento argentino, de la calidad de Daniela.

Verificado: no existe una voz masculina es-AR publicada para Piper ni en los modelos exportados por sherpa-onnx
(`.github/workflows/export-piper.yaml` de k2-fsa/sherpa-onnx solo lista `es_AR-daniela-high`). Supertonic y Kokoro
tienen voces masculinas en español, pero con acento neutro, no rioplatense. No se agrega ninguna voz sin licencia
verificada (MODEL_LICENSES).

Opciones (decide el propietario):
1. **Mi voz con una grabación autorizada:** el propietario (u otro hombre argentino que lo autorice) graba 10–20 s en
   Voice Lab → Mi voz. Ya funciona con el modelo instalado desde archivo (D-030). Inmediato, sin entrenamiento.
2. **Entrenar una voz Piper como Daniela** con los hablantes masculinos del corpus argentino OpenSLR 61
   (CC BY-SA 4.0, el mismo de Daniela; uso comercial restringido igual que Daniela). Requiere varias horas de GPU
   (los runners gratuitos de GitHub no tienen GPU) y no debe hacerse sin autorización del propietario.
3. **Mi voz con una muestra de un hablante masculino de OpenSLR 61:** técnicamente posible, pero es clonar a un
   tercero; los voluntarios grabaron para síntesis de voz bajo CC BY-SA 4.0, aun así requiere decisión explícita.

**Propietario (03/12):** "dejemos lo de la voz y sigamos": queda pospuesta, sin elegir opción.

## D-033 · Logo e ícono aportados por el propietario (2026-12-03)

El propietario entregó la imagen del logo (oído + libro + play en cian, "KB PLAYBOOK") y pidió que sea el logo y el
ícono "o algo muy similar". Se guarda el original en `docs/brand/kb-playbook-logo-propietario.jpg` (aportado por el
propietario; él responde por sus derechos de uso). El emblema se recortó del original y se separó del fondo
(transparencia por saturación/brillo) para: ícono adaptativo (`drawable-nodpi/ic_launcher_foreground.png`, 432 px,
56 % del lienzo), ícono monocromo (Android 13+), pantalla de inicio y logo horizontal de la app ("KB" cian +
"PLAYBOOK" claro). Fondo del ícono: pizarra azulada en degradado, como el del original. Sustituye al emblema vectorial
dorado anterior. El tema de la app sigue dorado: cambiarlo a cian es decisión del propietario.

**Propietario (03/12):** el nombre bajo el ícono queda "KB-PLAYBOOK", con guion ("dejalo con guion").

## D-034 · Inicio de la fase 9 (2026-12-03)
Tras el resumen de lo pendiente (prueba en el teléfono, decisiones abiertas, fases 9 y 10), el propietario respondió
"EXCELENTE, CONTINUA". Se toma como autorización para empezar la fase 9 (calidad). Las fases 1 a 8 **no** se dan por
cerradas: falta la prueba del propietario en su teléfono y su aceptación explícita. Las decisiones D-001, D-008, D-024
y D-030 siguen pendientes. Alcance de esta primera tanda: textos sin traducir, accesibilidad (nombres para TalkBack y
zonas táctiles de 48 dp, auditadas en el emulador) y medición de apertura y memoria en CI.

## D-035 · Lector tipo libro (EPUB y PDF) (2026-12-20)
Pedido del propietario: "un lector de EPUB y PDF, tipo libro, donde pueda pasar las hojas, marcar, etc., al estilo
Kindle, por si no quiero escuchar el libro y solo lo quiero leer". Diseño elegido:
- **Mismo texto que la narración.** El lector usa los párrafos normalizados y las oraciones del segmentador que usa el
  plan de narración. Así cada posición de lectura corresponde exactamente a un segmento narrado: "Escuchar desde aquí"
  arranca en la oración visible y, al abrir el lector, se ofrece ir a donde se dejó de escuchar.
- **Páginas reales, no desplazamiento.** La paginación es código puro (JVM, con pruebas) y mide las líneas con el mismo
  motor de texto de Compose que las dibuja (sin guiones automáticos y con salto de línea simple, para que lo medido y lo
  dibujado coincidan). Cambiar letra, interlineado o márgenes vuelve a paginar sin perder el lugar.
- **PDF con sus páginas originales** mediante `PdfRenderer` de Android (sin dependencias nuevas), con zoom, y un modo
  "Texto adaptable" que usa el texto extraído. La correspondencia página PDF ↔ texto es **proporcional**, no exacta.
- **Marcadores, resaltados (4 colores) y notas** en tablas nuevas de Room (versión 4, migración automática probada) que
  entran en los respaldos; la posición de lectura también. Preferencias del lector (letra, tema día/sepia/noche,
  interlineado, márgenes, justificado, pantalla encendida) en `kb_reader`, también en el respaldo.
- **Limitaciones aceptadas en esta versión** (KI-045 a KI-047): el texto del EPUB se muestra sin imágenes ni cursivas;
  la selección es por oraciones (se puede extender), no letra por letra; no hay paso de página con las teclas de volumen.
- La fase 9 sigue abierta y las fases 1–9 siguen esperando la prueba y aceptación del propietario.

**Propietario (20/12):** pidió "configurar más la parte de lectura, como color nocturno, sepia, tamaño y algunas cosas
más". Se agregaron fondos (8), modo noche automático, brillo propio, luz cálida, más fuentes y espacios, teclas de
volumen, modos de toque, orientación y opciones del pie. Sin dependencias nuevas: las fuentes extra son las del sistema
(no se agregó, por ejemplo, una fuente para dislexia, que requeriría registrar su licencia).

## D-036 · Fase 9.1: calentamiento, pronunciación de números, eficiencia de voces y controles del lector (2026-12-21)
El propietario pidió la "FASE 9.1" con prioridades explícitas: 1) eliminar el calentamiento (Galaxy S23 FE, Supertonic 3,
narrador M1), 2) corregir la narración de números, 3) conservar la claridad de M1, 4) mejorar el acceso a los ajustes
del lector, 5) estabilidad y estética. Indicó no reconstruir la app y "no declarar solucionado el problema térmico hasta
comprobarlo en un teléfono físico". Decisiones de implementación:
- **Causas encontradas por auditoría de código** (detalle en PERFORMANCE_REPORT): el productor de audio sintetizaba
  también en pausa hasta llenar el búfer (hasta 120 s de audio en Alta calidad); no tenía histéresis (sondeaba cada
  250 ms y sintetizaba a ráfagas por cada frase consumida); el motor usaba 4 hilos con la **espera activa** de ONNX
  Runtime activada (sherpa-onnx 1.13.6 no la desactiva: verificado en su código fuente, `session.cc`); la preparación
  en segundo plano podía correr a la vez que la narración sin descansos; la posición se escribía en Room cada 2 s; el
  temporizador del reproductor recorría todo el libro cada segundo, también en pausa; el visualizador analizaba a la
  frecuencia de la pantalla (hasta 120 Hz) y seguía copiando audio con la pantalla apagada.
- **Cambios:** gobernador de inferencia con estado térmico de Android (API 29+) y margen térmico (API 30+); umbrales alto
  y bajo con esperas calculadas; ninguna inferencia en pausa; descansos proporcionales según temperatura; hilos según
  temperatura (bajan al instante, suben tras 60 s frescos); espera activa desactivada mediante el archivo de
  configuración de sesión que sherpa-onnx acepta en `provider`; la preparación en segundo plano cede el motor mientras
  hay narración y espera si el teléfono está muy caliente; posición en Room como mucho cada 30 s; visualizador a ~30 fps
  y suspendido con la pantalla apagada.
- **Calidad intacta:** no se tocan los pasos de difusión de Supertonic (5) ni la voz; los hilos solo cambian la velocidad.
- **Sin NNAPI/XNNPACK por ahora:** no hay forma de medirlos con validez en el emulador de CI y el pedido exige no inventar.
- Las cifras de CI son del emulador; el problema térmico sigue **abierto** hasta la prueba del propietario en su teléfono.

**Cierre (2026-12-21):** el propietario aceptó explícitamente cerrar la fase 9.1 ("Cerrar fase 9.1") después de probar
el APK en su S23 FE ("funciona muy bien", "ya no calienta") y con la CI 50777248986 en verde (incluye siglas y
direcciones web). La lectura en desplazamiento continuo (KI-050) queda fuera del cierre.

## D-037 · Correcciones tras la fase 9.1: sesiones largas y años compuestos (2026-12-23)
Informes del propietario con el APK 9.1: (1) tras unos 35 min de narración "el búfer se llena hasta 512 MB" y aparecen
pausas largas; (2) los años como 1545 se oyen "mil quinientos cuarenta … cinco". Son correcciones de errores, no una fase
nueva. (1) La cola de ExoPlayer acumulaba todas las frases de la sesión: se acota a 2 minutos de audio escuchado (el
archivo sigue en la caché). No hay medición en el teléfono, así que Voice Lab ahora muestra memoria del proceso, frases
en cola y pausas por falta de audio. (2) El texto normalizado ya era correcto; la pausa la hace Supertonic en "y". Solo
para Supertonic en español se envía la grafía simple de 31–99 que admite la Ortografía de la RAE (2010):
"cuarentaicinco", "treintaidós", "cincuentaiún". El texto mostrado no cambia y solo se regeneran esos fragmentos.

**Ampliación (2026-12-24): pausas sin signos y acentuación.** El propietario informó pausas de coma o punto donde el
texto no tiene signos y errores de acento. Revisado el código de sherpa-onnx 1.13.6 (`offline-tts-supertonic-impl.cc`,
`text-utils.cc`, `offline-tts-supertonic-unicode-processor.cc`): `ChunkText` parte el texto a los 300 caracteres en el
último espacio e inserta 0,3 s de silencio, y `PreprocessText` agrega "." a todo trozo que no termina en puntuación. Se
pasa `max_len=1000` (los fragmentos del plan miden hasta 400) y los fragmentos que no cierran la oración (cortes de
oraciones largas, oraciones partidas entre párrafos, incisos de diálogo) se sintetizan con coma final y sin pausa de
párrafo. No se cambió la segmentación del plan, para no mover posiciones guardadas, marcadores ni resaltados. Acento:
Supertonic es grafémico y no acepta fonemas; la app solo puede corregir texto (tildes sueltas de PDF). Para palabras
concretas mal acentuadas está el diccionario de pronunciación; se piden ejemplos al propietario antes de otra cosa.
