# Roadmap — KB-PLAYBOOK

Las fases siguen la §28 de `docs/MASTER_PROMPT.md`. Se cierra una fase solo con sus criterios de
`ACCEPTANCE_CRITERIA.md` cumplidos y con evidencia. Cada cierre se informa al propietario.

| Fase | Objetivo | Estado |
|---|---|---|
| 0 | Auditoría, viabilidad, arquitectura, documentación y CI | **Completada** (CI verde; el propietario autorizó la fase 1) |
| 1 | Motor de narración: TTS del sistema + ≥1 neuronal integrado, segmentación, búfer, caché, posición | **En revisión**: implementada y probada en CI; falta la prueba en el teléfono del propietario |
| 2 | Procesamiento de libros: EPUB, PDF, TXT, DOCX, HTML, FB2, capítulos, limpieza, OCR | **Implementada y probada en CI** |
| 3 | Biblioteca: Room, importación SAF, Cover Finder, búsqueda, filtros, 5.000+ registros | **Implementada y probada en CI** (10 000 registros) |
| 4 | Diseño premium completo: 5 secciones, mini reproductor, temas, visualizadores reales | **Implementada**; en verificación en CI |
| 5 | Media3: segundo plano, MediaSession, notificación, Bluetooth, interrupciones, Smart Resume | **Implementada**; en verificación en CI |
| 6 | Modos auto, caminata, descanso, estudio, inmersivo; Android Auto; tablets | **Implementada**; CI verde |
| 7 | Exportación MP3, sonidos ambientales, listas, respaldos, estadísticas, comandos | **Implementada** (M4A; MP3 pendiente D-024); CI verde |
| 8 | Smart Recap, catálogo avanzado de voces, KB My Voice (experimental) | **En desarrollo**: Recap, My Voice y pronunciación hechos; voz de diálogos implementada; falta la aceptación del propietario |
| 9 | Calidad: rendimiento, seguridad, accesibilidad, batería, estabilidad | **En desarrollo** (D-034): accesibilidad, traducción y medición de apertura/memoria |
| 10 | Distribución: APK/AAB firmados, manual, privacidad, Play Store | Pendiente |

## Próximo paso propuesto (fase 1)

1. Integrar sherpa-onnx dentro de la app, con el fonemizador detrás de la interfaz `Phonemizer` (D-001).
2. `engine-cache`: síntesis a WAV por segmento con `synthesizeToFile`, clave de caché y límites de tamaño.
3. Reproducción continua sin huecos de los segmentos en caché con Media3 ExoPlayer, más guardado de `TextPosition`.
4. Primera voz neuronal en español con licencia verificada, descargable desde la app con un toque y con verificación SHA-256; medir RTF en emulador y en un teléfono real.
5. Pruebas: texto largo (más de 500 páginas sintéticas), cambio de voz y de velocidad, interrupción y reanudación.
