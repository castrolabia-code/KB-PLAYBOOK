# Informe de pruebas — KB-PLAYBOOK

Toda cifra de este informe sale de una ejecución registrada. Las pruebas que requieren hardware físico
se indican como tales y **no** se dan por aprobadas.

## Ejecución de referencia: CI verde completo

**GitHub Actions, workflow `ci`, ejecución 46958661839** — commit `838be8f` (2026-12-02):
https://github.com/castrolabia-code/kb-playbook/actions/runs/46958661839

| Job | Resultado | Detalle |
|---|---|---|
| Compilación, pruebas unitarias y lint | ✅ success | APK por ABI, AAB sin firmar, 36 pruebas JVM, lint sin problemas |
| Emulador API 35 (Pixel 6, x86_64, locale es-419) | ✅ success | 5 de 5 pruebas instrumentadas |
| Emulador API 29 (mínimo soportado) | ✅ success | 5 de 5 pruebas instrumentadas |

### Evidencia de las pruebas instrumentadas (extraída del log del job)

**Instalación real de una voz** (`piper-es_MX-claude-high`, 67 MB, descarga desde GitHub y verificación SHA-256):
API 35 en 37,5 s y API 29 en 23,3 s.

**RTF en el emulador** (CPU x86_64 de 2 núcleos, 1 hilo de inferencia, sin contar el primer segmento, que incluye la carga):

| Voz | API 35 | API 29 |
|---|---|---|
| Piper claude (high) | **0,173** | **0,191** |
| Supertonic 3 F1 | **0,397** | **0,397** |
| Supertonic 3 M1 | **0,401** | **0,397** |

**Narración completa** (8 segmentos, 2 párrafos, velocidad 2,0×): terminó sin errores y con **0 faltas de búfer**
(API 35: 15,4 s; API 29: 16,0 s). Caché resultante: aproximadamente 1,2 MB.

**Smart Resume**: detenida en `TextPosition(0, 2, 0)`, retomó en `TextPosition(0, 2, 0)` en ambas APIs. Con
una versión distinta del texto, la posición vieja se descarta y arranca en el segmento 0.

**TTS del sistema** (Google TTS en el emulador): API 35 con 26 voces (14 sin conexión), incluidas 4 voces
`es-US` locales; API 29 con 9 voces (8 sin conexión).

**Captura real**: `01_laboratorio_inicio.png` (1080×2400, API 35), recuperada del log y revisada: la
identidad negro y dorado se ve correcta y la UI está en español.

### Ejecuciones anteriores que fallaron (corregidas)

| Ejecución | Falla | Causa y corrección |
|---|---|---|
| 46950117725 / 46950363753 | Canceladas | Eventos de push llegaron con demora y fuera de orden y la concurrencia por rama los cancelaba → concurrencia por commit |
| 46951151827 / 46951333387 | API 29: `Test run failed to complete` | El emulador aún no aceptaba instalaciones → espera del gestor de paquetes + reintento |
| 46953534065 | Publicación de evidencia y API 29 `Broken pipe` | Script de evidencia frágil y `-change-locale` reiniciaba el sistema en API 29 → TestStorage y locale solo en API 35 |
| 46956675168 | `initializationError` en `NeuralNarrationTest` | Un método de prueba devolvía `StringBuilder` (no `void`) → retorno `Unit` explícito |

## Pruebas unitarias (JVM) — 36 de 36 aprobadas

| Módulo | Suite | Pruebas |
|---|---|---|
| engine-text | SentenceSegmenterTest, TextNormalizerTest, NarrationPlannerTest, LongBookPlannerTest | 20 |
| engine-cache | AudioSegmentCacheTest, AudioSegmentCacheCommitTest, WavWriterTest | 8 |
| engine-voicepack | VoicePackInstallerTest | 8 |

Incluyen la reanudación de una descarga cortada (servidor HTTP local con `Range`), el rechazo de un
hash incorrecto, de path traversal, de enlaces simbólicos y de paquetes que superan el tamaño
permitido, la invalidación de la caché por voz y por parámetros, la protección de libros fijados y la
garantía de que nunca se borran archivos fuera de la caché, además de un libro sintético de 500 páginas
(1 075 195 caracteres) preparado en 89 ms sin perder texto.

## Matriz de pruebas obligatorias (§29)

| Prueba | Tipo | Estado |
|---|---|---|
| Segmentación y normalización de texto en español | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Libros de más de 500 páginas (preparación del texto) | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Interrupción de síntesis (descarga o caché atómica) | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Restauración de progreso (Smart Resume) | Automatizada (emulador) | ✅ Ejecutada y aprobada |
| Cambio de velocidad (no invalida caché; narración a 2,0×) | Automatizada (emulador + JVM) | ✅ Ejecutada y aprobada |
| Cambio de narrador (la clave cambia con la voz) | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Descargas interrumpidas | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Arranque en API 29 y 35 | Automatizada (emulador) | ✅ Ejecutada y aprobada |
| Modo preparado (worker real) | Automatizada (emulador) | En ejecución en CI (commit `ac384de`) |
| Narración audible y naturalidad en un teléfono | **Requiere hardware** | Pendiente (propietario) |
| RTF en un teléfono ARM real | **Requiere hardware** | Pendiente (propietario) |
| PDF, EPUB, DOCX, HTML, FB2, MP3, M4B, dañados, protegidos, duplicados | Automatizada | Pendiente (fase 2) |
| Biblioteca con 5.000+ registros | Automatizada | Pendiente (fase 3) |
| Modo avión, falta de almacenamiento, pérdida de conexión | Automatizada | Pendiente (fases 3 y 5) |
| Cierre inesperado, reinicio, orientación, pantalla bloqueada, reproducción prolongada | Automatizada o hardware | Pendiente (fase 5) |
| Exportación MP3, restauración de respaldos | Automatizada | Pendiente (fase 7) |
| Batería, temperatura, Bluetooth real, Android Auto físico | **Requiere hardware** | Pendiente |
