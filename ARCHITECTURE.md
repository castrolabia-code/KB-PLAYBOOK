# Arquitectura — KB-PLAYBOOK

## Principios

1. **Funcionalidad real**: ninguna pantalla muestra controles sin efecto.
2. **Offline primero**: nada esencial requiere red; lo online es opcional y viene desactivado.
3. **Motor reemplazable**: la UI y el reproductor solo conocen `TtsEngine`, nunca un motor concreto.
4. **Original intacto**: los documentos importados no se modifican; se trabaja sobre una representación interna derivada.
5. **Posición textual canónica**: `TextPosition(capítulo, segmento, desplazamiento)`; el tiempo es derivado.
6. **Determinismo**: la misma entrada y configuración producen los mismos segmentos, base de las claves de caché.

## Módulos actuales (fase 1)

```
app ──► core-design
  ├──► engine-text ──────────► core-model
  ├──► engine-tts ───────────► core-model
  └──► engine-tts-neural ──► engine-tts, engine-voicepack, engine-cache (+ AAR sherpa-onnx)
```

| Módulo | Tipo | Responsabilidad |
|---|---|---|
| `core-model` | Kotlin/JVM puro | Tipos de dominio: `TextPosition`, `VoiceDescriptor`, `EngineCapabilities`, `EngineKind`. Sin Android. |
| `engine-text` | Kotlin/JVM puro | Normalización (Unicode NFC, guiones de corte, saltos de línea) y segmentación en oraciones para español; `NarrationPlanner` produce segmentos direccionables. Probado con JUnit en la JVM. |
| `engine-tts` | Biblioteca Android | Interfaz `TtsEngine` (voces, capacidades, `speak`, `synthesizeToFile`, eventos) y el adaptador `AndroidSystemTtsEngine`. |
| `core-design` | Biblioteca Android (Compose) | Paleta, `KbTheme` (premium, oscuro, claro, sepia, según sistema), formas, tipografía y preferencia de reducir movimiento. |
| `engine-cache` | Kotlin/JVM puro | `AudioCacheKey` (libro, hash del texto, voz, versión del modelo, parámetros, posición), `AudioSegmentCache` (escritura atómica, LRU, libros fijados, aislamiento de rutas) y `WavWriter`. |
| `engine-voicepack` | Kotlin/JVM puro | `VoiceCatalog` declarativo (paquetes, voces, licencias, SHA-256) y `VoicePackInstaller` (descarga reanudable, verificación, extracción segura de .tar.bz2). |
| `engine-tts-neural` | Biblioteca Android | `SherpaOnnxEngine`: VITS/Piper y Kokoro con sherpa-onnx; síntesis a PCM y WAV con métricas de RTF. |
| `engine-documents` | Kotlin/JVM puro | Detección de formato, `SafeZip`, `HtmlText`, parsers EPUB, TXT, DOCX, HTML y FB2, `ChapterDetector`, `PdfTextCleaner`, `LanguageGuess`, `Isbn`. |
| `engine-documents-pdf` | Biblioteca Android | `PdfExtractor` (PdfBox-Android) y `PdfOcr` (ML Kit), con progreso, cancelación y reanudación. |
| `core-database` | Biblioteca Android (Room) | Libros, etiquetas, colecciones, marcadores, FTS4, `LibraryQuery` dinámica, Paging; esquemas v1–v2 exportados. |
| `core-audio` | Kotlin/JVM puro | `SpectrumAnalyzer` (FFT, bandas, forma de onda, nivel) y `PcmRingBuffer` para visualizadores. |
| `engine-metadata` | Kotlin/JVM puro | `MatchScorer`: coincidencias de catálogo con niveles de confianza. |
| `app` | Aplicación | `AppGraph`, `BookStore` (archivos, audio, referencia), `LibraryRepository`, `ImportManager`, `FolderScanner`, Cover Finder (`covers/`), `NarrationController`, `AudioBookController` (búfer, caché, Media3, Smart Resume), `PositionStore` y el laboratorio de narración. |

## Módulos previstos (se crean cuando su fase tenga código real)

| Fase | Módulos |
|---|---|
| 1 | ✅ `engine-cache`, `engine-voicepack`, `engine-tts-neural` |
| 2 | ✅ `engine-documents`, `engine-documents-pdf` (incluye OCR) |
| 3 | ✅ `core-database`, `engine-metadata`; biblioteca, importación y Cover Finder dentro de `app` (se separarán en módulos `feature-*` en la fase 4) |
| 4 | ✅ `core-audio`; pantallas en `app/ui` (Inicio, Reproductor, Voice Lab, Ajustes) y `PlaybackManager` |
| 5 | `core-audio` (Media3: `MediaLibraryService`, sesión, foco de audio) |
| 6 | `feature-car` (modo auto y Android Auto) |
| 7 | `feature-audio-export`, `feature-playlists`, `feature-backup`, `feature-stats` |
| 8 | `feature-recap`, `engine-summarization`, `engine-voice-cloning` (experimental) |

Reglas de dependencia: `feature-*` dependen de `core-*` y de `engine-*`, nunca entre sí; los
`engine-*` no dependen de Android UI; `core-model` no depende de nada. Así se evitan ciclos.

## Flujo de narración (implementado en la fase 1)

```
Documento ─► engine-documents ─► RawChapter[] ─► NarrationPlanner ─► PreparedSegment[]
                                                                       │
     Reproductor (Media3) ◄── engine-cache ◄── cola de síntesis ◄──────┘
         │                     (clave: libro, versión del texto, voz, versión del modelo, parámetros)
         └─► guarda TextPosition en cada cambio de segmento (Smart Resume)
```

- **Modo inmediato** (implementado): el productor sintetiza hasta tener `targetAheadMs` (45 s) de audio por delante de la reproducción y se pausa al llegar, para ahorrar batería y almacenamiento. Si el reproductor alcanza al productor, se cuenta una "falta de búfer" y se reanuda solo.
- **Modo preparado**: un `Worker` de WorkManager llena la caché por capítulo o libro, con las restricciones Wi-Fi o carga si el usuario las pide.

## Motores de voz

- `AndroidSystemTtsEngine`: integrado. Capacidades: velocidad, tono y síntesis a archivo. No entrega PCM en vivo durante `speak`.
- Motor neuronal: integrado en proceso (D-001), sin instalaciones extra para el usuario. El fonemizador queda detrás de `Phonemizer` para poder reemplazar espeak-ng (GPL-3.0) si la app se publica cerrada.
- La UI de Voice Lab habilita controles a partir de `EngineCapabilities`, nunca de supuestos.

## Visualizadores (fase 4)

Solo con audio real: el PCM de los segmentos en caché (WAV) se analiza con FFT al reproducir con
Media3 (`AudioProcessor` o `TeeAudioProcessor`). Sin PCM disponible, el visualizador se desactiva; nunca
se simula con animación aleatoria.

## Seguridad

Ver `SECURITY.md`. Resumen: sin permisos en la fase 0; EPUB/ZIP con límites de tamaño, de entradas y
de profundidad y normalización de rutas; HTML sanitizado; modelos verificados por SHA-256; sin backup
automático.

## Política de dependencias

- Solo versiones estables, publicadas hace más de dos semanas, verificadas en el repositorio Maven de origen.
- Licencia verificada y registrada en `THIRD_PARTY_NOTICES.md` antes de agregar una dependencia.
- Versiones centralizadas en `gradle/libs.versions.toml`.
- Las actualizaciones mayores (por ejemplo AGP 9) se hacen en un commit dedicado y con CI verde.
