# Estado del proyecto — KB-PLAYBOOK

**Última actualización:** 2026-12-02 · **Fase activa:** 4 (diseño premium) · **Rama:** `claude/serene-galileo-gxbtyp`

## Resumen
- **Fases 0 a 3 implementadas y verificadas en CI** (última ejecución verde: 46975284340, API 29 y 35).
- El propietario autorizó avanzar ("sigue"). **Pendiente del propietario:** probar el APK en su teléfono
  (narración audible, RTF real, importación de sus libros).
- Voz predeterminada: Daniela (es-AR). 18 voces en el catálogo (D-012). Licencias de venta: ver D-001 y D-008.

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
| Biblioteca | Pantalla Biblioteca (cuadrícula/lista, búsqueda, selección múltiple, ficha) | Implementada | Captura en CI |
| Biblioteca | Importación de archivos, carpetas y "Compartir"; modo referencia; duplicados | **Probada** (archivos), Implementada (carpetas) | `BookImportTest` |
| Biblioteca | Cover Finder (Open Library, Google Books, propia, tipográfica, masivo) | **Probada** (parseo y consulta real) | `CoverFinderTest` |
| Audio | Audiolibros MP3/M4B/M4A con capítulos y retoma | **Probada** (M4A reales) | `AudioBookTest` |
| Diseño | Identidad, temas base, portada tipográfica | Implementada | — |
| UI | Home, Player completo, mini reproductor, Voice Lab final, Settings, visualizadores | Pendiente | **Fase 4** |
| Audio | Segundo plano con pantalla apagada, notificación, Bluetooth | Pendiente | Fase 5 |
| Resto | Modos, Android Auto, MP3 export, ambientales, listas, respaldos, estadísticas, Recap, My Voice | Pendiente | Fases 6 a 8 |

## Decisiones pendientes del propietario
1. **Antes de publicar:** licencia del proyecto (D-001) y voces del catálogo comercial (D-008/D-012).

## Próxima acción
Fase 4: diseño premium (Home, Player con mini reproductor, Voice Lab, Settings, temas completos, animaciones
con opción de reducirlas y visualizadores con audio real).

## Para retomar en una sesión nueva
- Clonar `castrolabia-code/kb-playbook` y trabajar en la rama indicada arriba.
- SDK local: `cmdline-tools` desde `dl.google.com`, luego `platforms;android-36` y `build-tools;36.0.0`.
- La evidencia de CI está en los logs del job `instrumented` (líneas `KbPerf` y bloques de evidencia).
