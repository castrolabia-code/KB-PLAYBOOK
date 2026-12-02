# Estado del proyecto — KB-PLAYBOOK

**Última actualización:** 2026-12-02 · **Fase activa:** 1 (motor de narración), en revisión · **Rama:** `claude/serene-galileo-gxbtyp`

## Resumen
- **Fase 0 completada.** El repositorio estaba vacío al empezar; arquitectura, documentación y CI listos.
- **Fase 1 implementada y probada en CI** (ejecución 46958661839, todo en verde, API 29 y 35). Falta la
  prueba de escucha y la medición en el teléfono del propietario.
- Voz predeterminada: **Daniela (es-AR)**, elegida por el propietario. El catálogo tiene 18 voces (ver D-012).
- Licencias: Daniela, Miro, Ald y Davefx **no son aptas para venta** (D-008). Supertonic 3 y Kokoro sí, con sus condiciones.

## Estado por función
Estados: Pendiente · En desarrollo · Implementada · Probada · Experimental · Bloqueada.

| Área | Función | Estado | Evidencia o nota |
|---|---|---|---|
| Base | Proyecto multi-módulo y CI (build, lint, unitarias, emulador API 29 y 35) | **Probada** | Ejecución 46958661839 |
| Texto | Normalizador, segmentador para español, plan con `TextPosition` | **Probada** | 20 pruebas JVM, libro de 500 páginas en 89 ms |
| Voz | Motor TTS del sistema (`AndroidSystemTtsEngine`) | **Probada** | Informe TTS en emulador |
| Voz | Motor neuronal integrado (sherpa-onnx: Piper, Kokoro, Supertonic) | **Probada** | RTF 0,17 a 0,40 en emulador |
| Voz | Catálogo de 18 voces con licencia visible | **Implementada** | Supertonic, Miro y Kokoro sin prueba en emulador todavía (sí en servidor) |
| Voz | Descarga con un toque: reanudable, SHA-256, extracción segura | **Probada** | 8 pruebas JVM + instalación real en emulador |
| Audio | Caché persistente por segmento (claves, atómica, LRU, fijado) | **Probada** | 8 pruebas JVM + emulador |
| Audio | Narración inmediata con búfer y Media3 | **Probada** | 0 faltas de búfer a 2,0× |
| Audio | Smart Resume (posición textual y retroceso de 3 s) | **Probada** | API 29 y 35 |
| Audio | Modo preparado en segundo plano (WorkManager) | Implementada | Prueba instrumentada en CI (commit `ac384de`) |
| Diseño | Paleta, temas, emblema, icono adaptativo y monocromático, splash | Implementada | Captura real revisada |
| UI | Laboratorio de narración (voces, reproductor, métricas, preparación) | Implementada | Captura real en API 35 |
| UI | Home, Library, Player completo, Voice Lab final, Settings, mini reproductor | Pendiente | Fases 3 a 5 |
| Documentos | EPUB, PDF, TXT, DOCX, HTML, FB2, OCR | Pendiente | Fase 2 |
| Audio | Segundo plano con pantalla apagada (MediaSessionService), notificación | Pendiente | Fase 5 |
| Resto | Cover Finder, modos, Android Auto, MP3, ambientales, listas, respaldos, estadísticas, Recap, My Voice | Pendiente | Fases 3 a 8 |

## Decisiones pendientes del propietario
1. **Aceptar la fase 1** después de probar el APK en su teléfono.
2. **D-001 (antes de publicar)**: app de código abierto GPL-3.0 o cerrada con fonemizador propio (afecta a las voces Piper y Kokoro; Supertonic no usa espeak-ng).
3. **D-008/D-012 (antes de publicar)**: qué voces van en la versión comercial.

## Próxima acción
1. Que el propietario instale `app-arm64-v8a-debug.apk` (artefacto `KB-PLAYBOOK-debug-apk`) y pruebe Daniela y Supertonic.
2. Con la aceptación: **fase 2**, importación y extracción de libros (EPUB, PDF y TXT primero), capítulos y limpieza.

## Para retomar en una sesión nueva
- Clonar `castrolabia-code/kb-playbook` y trabajar en la rama indicada arriba.
- SDK local: instalar `cmdline-tools` desde `dl.google.com` y luego `platforms;android-36` y `build-tools;36.0.0` (ver `BUILD_INSTRUCTIONS.md`).
- sherpa-onnx se descarga solo en la primera compilación (D-010).
- La evidencia de CI se lee en los logs del job `instrumented` (los artefactos no se pueden descargar desde el entorno de la nube).
