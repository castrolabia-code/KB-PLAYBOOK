# Estado del proyecto — KB-PLAYBOOK

**Última actualización:** 2026-12-21 · **Fase activa:** 9 (D-034); **9.1 cerrada** con aceptación del propietario (2026-12-21); 1 a 8 esperan la prueba en el teléfono · **Rama:** `claude/serene-galileo-gxbtyp`

## Resumen
- **Fases 0 a 3 verificadas en CI** (ejecución verde 46975284340). **Fases 4 y 5**: compilación, lint y 13 de 14 pruebas instrumentadas en verde; la 14.ª (`PlayerUiTest`) fallaba por un error de la propia prueba (hilo), corregido en la fase 6.
- **Fase 6 implementada**; verificación en CI en curso (ver TEST_REPORT).
- El propietario autorizó avanzar ("sigue"). **Pendiente del propietario:** probar el APK en su teléfono
  (narración audible, RTF real, importación de sus libros).
- Voz predeterminada: Daniela (es-AR). 18 voces en el catálogo (D-012). Licencias de venta: ver D-001 y D-008.

## Correcciones tras la 9.1 (2026-12-23, D-037)
Pausas largas tras ~35 min (cola del reproductor sin límite, KI-052) y pausa en años compuestos con Supertonic (KI-053):
**implementadas** y probadas en CI (51407151047). Pausas de puntuación donde no hay signos (KI-054): **implementado**,
CI pendiente. Acentuación (KI-055): límite del modelo; se piden ejemplos al propietario. Todo pendiente de confirmar en el teléfono.

## Fase 9.1 (2026-12-21) — **CERRADA**
Cerrada el 2026-12-21 con la aceptación explícita del propietario ("Cerrar fase 9.1") tras la CI 50777248986 en verde
(compilación, API 29 y API 35) y su prueba en el S23 FE.

| Parte | Estado | Evidencia |
|---|---|---|
| Calentamiento: gobernador térmico, sin inferencia en pausa, espera activa apagada, ≤ 2 hilos | **Probada** en emulador y **confirmada por el propietario en el S23 FE** ("ya no calienta") | CI 50709477900 y 50719245637: `ThermalGovernorTest`, `supertonic_threads.txt` (PERFORMANCE_REPORT §5) |
| KB Smart Pronunciation (v2: siglas, direcciones web y correos) | **Probada** (JVM, 18 pruebas; emulador API 29 y 35; audio real con M1) | La CI 50713620835 encontró un error solo de Android (`\G` en regex), corregido; `SpeechNormalizerDeviceTest` y `NeuralNarrationTest.c2` aprobadas en CI 50719245637; siglas y web en CI 50777248986 |
| Eficiencia de voces en Voice Lab | **Probada** (JVM y emulador) | `VoiceEfficiencyTest` JVM 4/4; instrumentada aprobada en CI 50713620835 (7 voces, PERFORMANCE_REPORT §5.g) |
| Controles inmersivos del lector y panel rápido | **Probada** (API 29 y 35) | `ReaderUiTest.controlesInmersivos` en CI 50719245637 |
| Lectura en desplazamiento continuo | Pendiente (fuera del cierre, queda para otra fase) | KI-050 |

**Devolución del propietario (2026-12-21):** probó el APK de la fase 9.1 y dijo "funciona muy bien". Después confirmó: "ya no
calienta" con M1 en su S23 FE (KI-051 resuelto, confirmación sin temperaturas medidas).

**Opcional para el propietario:** correr "Medir en este teléfono" en Voice Lab para ver categorías de eficiencia medidas en el
S23 FE, y escuchar siglas y direcciones web con M1.

**Próximo paso propuesto:** preparación para Play Store (decisiones pendientes D-001, D-008, D-024 y D-030 del propietario).

## Estado por función
Estados: Pendiente · En desarrollo · Implementada · Probada · Experimental · Bloqueada.

| Área | Función | Estado | Evidencia |
|---|---|---|---|
| Base | Multi-módulo, CI (build, lint, unitarias, emulador API 29 y 35) | **Probada** | Ejecución 46975284340 |
| Texto | Normalizador, segmentador, plan con `TextPosition` | **Probada** | 20 pruebas JVM |
| Voz | TTS del sistema, motor neuronal (Piper, Supertonic, Kokoro), catálogo de 18 voces | **Probada** | RTF 0,10 a 0,40 en emulador |
| Voz | Descarga de voces (reanudable, SHA-256, extracción segura) | **Probada** | JVM + emulador |
| Audio | Caché por segmento, narración inmediata, modo preparado, Smart Resume | **Probada** | Emulador |
| Documentos | EPUB, PDF, TXT, DOCX, HTML, FB2; DRM rechazado; limpieza de PDF | **Probada** | 22 pruebas JVM + PDF en emulador |
| Documentos | OCR de PDF escaneados (ML Kit) | **Probada** | `PdfOcrTest` API 29 y 35 |
| Biblioteca | Base de datos (FTS, filtros, orden, paginación, colecciones, etiquetas, edición masiva) | **Probada** | 10 000 libros en emulador |
| Interfaz | Idiomas ES, EN y PT con selector en Ajustes | Implementada | `LanguageTest` pendiente de CI |
| Fase 9 | Accesibilidad: nombres para TalkBack y zonas táctiles de 48 dp | Implementada | `AccessibilityTest` pendiente de CI |
| Fase 9 | Perfiles de rendimiento (automático, ahorro, equilibrado, alta calidad) | **Probada** (JVM) | `PerformancePlanTest` (3) |
| Fase 9 | Medición de apertura y memoria (emulador) | Implementada | `StartupMemoryTest` pendiente de CI |
| Biblioteca | Pantalla Biblioteca (cuadrícula/lista, búsqueda, selección múltiple, ficha) | Implementada | Captura en CI |
| Biblioteca | Importación de archivos, carpetas y "Compartir"; modo referencia; duplicados | **Probada** (archivos), Implementada (carpetas) | `BookImportTest` |
| Biblioteca | Cover Finder (Open Library, Google Books, propia, tipográfica, masivo) | **Probada** (parseo y consulta real) | `CoverFinderTest` |
| Audio | Audiolibros MP3/M4B/M4A con capítulos y retoma | **Probada** (M4A reales) | `AudioBookTest` |
| Diseño | Identidad, temas base, portada tipográfica | Implementada | — |
| UI | Home, Player completo, mini reproductor, Voice Lab final, Settings, visualizadores | Implementada | Capturas 01–05 en CI |
| Audio | Segundo plano con pantalla apagada, notificación, Bluetooth, llamadas | **Probada** (sesión) | `MediaSessionTest`; Bluetooth real: prueba del propietario |
| Modos | Auto, Caminata, Descanso, Estudio, Inmersivo | Implementada | Capturas 06–08 en CI (`ModesAndAutoTest`) |
| Auto | Android Auto: biblioteca navegable, búsqueda por voz, retoma | Implementada | `ModesAndAutoTest` con `MediaBrowser` real; auto real: prueba del propietario |
| UI | Tablets: navegación lateral y ancho de lectura | Implementada | — |
| Avanzadas | Estadísticas de escucha, listas manuales e inteligentes | Implementada | `StatsSummaryTest`; migración 2→3 en emulador |
| Avanzadas | Respaldos (cifrado opcional, restauración combinada y selectiva) | **Probada** (JVM) · emulador en CI | `BackupCryptoTest`, `BackupTest` |
| Avanzadas | Sonidos ambientales procedurales | **Probada** (JVM) | `AmbientGeneratorTest`; muestras enviadas al propietario |
| Avanzadas | Exportar audio M4A/AAC con metadatos | Implementada · emulador en CI | `ExportAudioTest`; MP3 pendiente (D-024) |
| Avanzadas | Órdenes de voz | Implementada | `VoiceCommandParserTest`; micrófono real: prueba del propietario |
| Fase 8 | KB Smart Recap (resumen extractivo local) | Implementada | `ExtractiveSummarizerTest` (JVM) |
| Fase 8 | KB My Voice: consentimiento, grabación, revisión de calidad, perfil local, borrado | Implementada · emulador en CI | `VoiceSampleCheckTest`, `MyVoiceStoreTest`, `MyVoiceTest` |
| Fase 8 | KB My Voice: guía de 4 pasos y subir una grabación (WAV/MP3/M4A/FLAC/OGG) | **Probada** (CI 47145031535, API 29 y 35) | `VoiceSampleImportTest` (8), `MyVoiceTest` |
| Fase 8 | KB My Voice: modelo español (Pocket TTS) convertido a ONNX y verificado | **Probada** (CI) · **no publicado** | `myvoice-export` 47076865031: paridad 5×10⁻⁷, tokens idénticos; D-030 |
| Fase 8 | KB My Voice: escuchar y narrar con tu voz | **Probada** (emulador, paquete real) · descarga automática bloqueada | `myvoice-device` 47081356221 (RTF 0,84, 1 hilo); se instala desde archivo; publicación: D-030 |
| Fase 8 | Diccionario de pronunciación | Implementada · emulador en CI | `PronunciationDictionaryTest` (5), `PronunciationStoreTest` (2), `PronunciationUiTest` |
| UI | Mejoras del propietario (2026-12-03): logo más grande; biblioteca con vistas (portadas, cuadrícula, lista, estantes)/tamaño/orden explícitos, menú al mantener apretada la portada, «Todos mis libros», «Seleccionar», «Borrar» uno o varios; reproductor con barra del libro, tarjeta de capítulo y texto en vivo | Implementada · emulador en CI | `SeekMathTest` (4, JVM), `LibraryManageTest`, `PlayerUiTest.capituloVisibleTextoEnVivoYBarraDelLibro` |
| Lector | Lector tipo libro EPUB/PDF: páginas, marcadores, resaltados, notas, búsqueda, escuchar desde aquí, PDF original (D-035) | **Probada** en emulador (CI 50660661245, API 29 y 35) | `ReaderTest` (6, JVM), `MigrationTest.migra3a4`, `ReaderUiTest` |
| Lector | Ajustes de lectura: 8 fondos, noche automática, brillo, luz cálida, fuentes, espacios, teclas de volumen, toque, orientación | **Probada** en emulador (CI 50660661245, API 29 y 35) | `ReaderUiTest.ajustesDeLectura` |
| Fase 8 | Voz distinta para los diálogos (mismo paquete) | Implementada | `DialogueSplitterTest` (6), `DialogueSynthesizerTest` (3); escucha real: prueba del propietario |

## Decisiones pendientes del propietario
1. **Antes de publicar:** licencia del proyecto (D-001) y voces del catálogo comercial (D-008/D-012).
2. **Exportación:** quedarse con M4A o agregar MP3 con LAME (LGPL) — D-024.
3. **Voz argentina masculina** (D-032): pospuesta por el propietario.
4. **My Voice:** dónde publicar el paquete del modelo (el repositorio es público) y si los términos de acceso de
   Kyutai permiten redistribuirlo — D-030. Opcional: modelo grande (24 capas) en lugar del estándar.

## Próxima acción
Que el propietario pruebe en su teléfono el lector tipo libro y sus ajustes (APK enviado 2026-12-20; CI 50660661245 en verde).
Que el propietario pruebe en su teléfono las mejoras de biblioteca y reproductor (APK enviado 2026-12-03).
Confirmar en CI la prueba `MyVoiceTest` y el arreglo de los controles externos (KI-040); decisión del propietario
sobre la publicación del modelo de My Voice (D-030); medir Pocket TTS en un teléfono real (KI-042).

## Para retomar en una sesión nueva
- Clonar `castrolabia-code/kb-playbook` y trabajar en la rama indicada arriba.
- SDK local: `cmdline-tools` desde `dl.google.com`, luego `platforms;android-36` y `build-tools;36.0.0`.
- La evidencia de CI está en los logs del job `instrumented` (líneas `KbPerf` y bloques de evidencia).
