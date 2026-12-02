# Roadmap — KB-PLAYBOOK

Las fases siguen la §28 de `docs/MASTER_PROMPT.md`. Se cierra una fase solo con sus criterios de
`ACCEPTANCE_CRITERIA.md` cumplidos y con evidencia. Cada cierre se informa al propietario.

| Fase | Objetivo | Estado |
|---|---|---|
| 0 | Auditoría, viabilidad, arquitectura, documentación y CI | **En revisión**: implementada, falta la evidencia de CI y la aceptación del propietario |
| 1 | Motor de narración: TTS del sistema + ≥1 neuronal, segmentación, búfer, caché, posición | Pendiente (bloqueada parcialmente por D-001 para el neuronal en release) |
| 2 | Procesamiento de libros: EPUB, PDF, TXT, DOCX, HTML, FB2, capítulos, limpieza, OCR | Pendiente |
| 3 | Biblioteca: Room, importación SAF, Cover Finder, búsqueda, filtros, 5.000+ registros | Pendiente |
| 4 | Diseño premium completo: 5 secciones, mini reproductor, temas, visualizadores reales | Pendiente |
| 5 | Media3: segundo plano, MediaSession, notificación, Bluetooth, interrupciones, Smart Resume | Pendiente |
| 6 | Modos auto, caminata, descanso, estudio, inmersivo; Android Auto; tablets | Pendiente |
| 7 | Exportación MP3, sonidos ambientales, listas, respaldos, estadísticas, comandos | Pendiente |
| 8 | Smart Recap, catálogo avanzado de voces, KB My Voice (experimental) | Pendiente |
| 9 | Calidad: rendimiento, seguridad, accesibilidad, batería, estabilidad | Pendiente |
| 10 | Distribución: APK/AAB firmados, manual, privacidad, Play Store | Pendiente |

## Próximo paso propuesto (fase 1)

1. Resolver D-001 (decisión del propietario).
2. `engine-cache`: síntesis a WAV por segmento con `synthesizeToFile`, clave de caché y límites de tamaño.
3. Reproducción continua sin huecos de los segmentos en caché con Media3 ExoPlayer, más guardado de `TextPosition`.
4. Prototipo neuronal aislado (sherpa-onnx + 1 voz Piper en español con licencia verificada): medir RTF en emulador y pedir al propietario una medición en un teléfono real.
5. Pruebas: texto largo (más de 500 páginas sintéticas), cambio de voz y de velocidad, interrupción y reanudación.
