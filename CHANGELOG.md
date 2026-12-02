# Changelog — KB-PLAYBOOK

## [0.2.0-fase1] — 2026-12-02

### Agregado
- Motor neuronal local integrado (sherpa-onnx 1.13.6, AAR oficial verificado por SHA-256).
- Catálogo de 7 voces en español: Daniela (Argentina), Claude y Ald (México), Davefx (España) y Kokoro Dora, Alex y Santa; licencia de cada una visible en la app.
- Descarga de voces con un toque: reanudable, verificada por SHA-256 y con extracción segura.
- Caché persistente de audio por segmento, con invalidación selectiva por voz, modelo, parámetros y texto.
- Narración continua con Media3: síntesis por delante con búfer, velocidad en el reproductor (no regenera audio) y pausas entre párrafos.
- Smart Resume: guarda la posición textual (capítulo, segmento y desplazamiento) y retoma retrocediendo 3 s.
- Laboratorio de narración con métricas reales: audio preparado por delante, RTF medido y faltas de búfer.
- APK por arquitectura; AAB sin x86 de 32 bits.
- Pruebas: 36 unitarias e instrumentadas de voz real (instalación, RTF, narración completa y retoma).

### Decisiones
- D-008 licencias de voces; D-009 velocidad en el reproductor; D-010 sherpa-onnx desde GitHub; D-011 APK por arquitectura.


## [0.1.0-fase0] — 2026-12-02

### Agregado
- Proyecto Android multi-módulo (`app`, `core-model`, `core-design`, `engine-text`, `engine-tts`) con Gradle 8.14.3, AGP 8.13.2 y Kotlin 2.3.21; minSdk 29, targetSdk 36.
- `engine-text`: normalizador (NFC, guiones de corte, saltos de línea, filtros desactivables) y segmentador de oraciones para español (¿¡, rayas de diálogo, abreviaturas, iniciales, siglas, decimales, puntos suspensivos y división de oraciones largas sin perder texto). 19 pruebas unitarias.
- `engine-tts`: interfaz multimotor `TtsEngine` y adaptador `AndroidSystemTtsEngine` (voces, velocidad, tono, eventos y síntesis a archivo).
- `core-design`: paleta de marca y temas premium negro/dorado, oscuro, claro y sepia.
- Emblema vectorial original (libro abierto, Play y ondas), icono adaptativo y monocromático, y pantalla de inicio.
- Pantalla funcional de diagnóstico de narración (ES/EN).
- CI en GitHub Actions: compilación, pruebas unitarias, lint, APK debug, AAB sin firmar y pruebas instrumentadas en emulador (API 29 y 35) con captura y evidencia del TTS.
- Documentación de la §30, más `docs/MASTER_PROMPT.md`, `DECISIONS.md`, `ACCEPTANCE_CRITERIA.md` y `CLAUDE.md`.

### Decisiones
- D-001: motor neuronal integrado en la app por pedido del propietario (calidad y simplicidad); la licencia de publicación (GPL-3.0 abierta o fonemizador propio cerrado) se decide antes de publicar.
- D-002 a D-007: herramientas, modularización, posición textual, backup, tipografía y alcance de la fase 0.
