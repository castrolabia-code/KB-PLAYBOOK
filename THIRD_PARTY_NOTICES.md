# Avisos de terceros — KB-PLAYBOOK

Dependencias incluidas en la compilación actual (fase 4). Todas son de código abierto con licencias
compatibles con la distribución comercial. Excepciones a tener en cuenta: **espeak-ng (GPL-3.0)**,
incluido en sherpa-onnx (ver D-001), y **ML Kit**, gratuito pero de código cerrado (ver D-013).

| Componente | Versión | Licencia | Uso |
|---|---|---|---|
| Kotlin stdlib | 2.3.21 | Apache-2.0 | Lenguaje |
| kotlinx.coroutines | 1.10.2 | Apache-2.0 | Concurrencia |
| AndroidX Core KTX | 1.17.0 | Apache-2.0 | Utilidades Android |
| AndroidX Core SplashScreen | 1.0.1 | Apache-2.0 | Pantalla de inicio |
| AndroidX Activity Compose | 1.12.4 | Apache-2.0 | Integración Compose |
| AndroidX Lifecycle (runtime-compose, viewmodel-compose) | 2.10.0 | Apache-2.0 | Ciclo de vida y ViewModel |
| Jetpack Compose (BOM) | 2026.06.01 (UI 1.11.4, Material3 1.4.0) | Apache-2.0 | Interfaz |
| sherpa-onnx (AAR de GitHub Releases, SHA-256 verificado) | 1.13.6 | Apache-2.0 | Síntesis neuronal local |
| ONNX Runtime (dentro del AAR de sherpa-onnx) | según sherpa-onnx 1.13.6 | MIT | Inferencia |
| espeak-ng (dentro del AAR de sherpa-onnx) | según sherpa-onnx 1.13.6 | **GPL-3.0** | Fonemización (ver D-001) |
| AndroidX Media3 ExoPlayer | 1.10.1 | Apache-2.0 | Reproducción continua |
| Apache Commons Compress | 1.28.0 | Apache-2.0 | Descompresión de paquetes de voz (.tar.bz2) |
| Apache Commons IO / Lang3 / Codec (transitivas) | 2.20.0 / 3.18.0 / 1.19.0 | Apache-2.0 | Dependencias de Commons Compress |
| AndroidX WorkManager | 2.10.5 | Apache-2.0 | Modo preparado y búsqueda masiva de portadas |
| AndroidX Room (runtime, ktx, paging) | 2.8.4 | Apache-2.0 | Base de datos de la biblioteca |
| Fuente Cormorant Garamond (Medium, SemiBold) | Cormorant Project, vía @expo-google-fonts 0.4.1 | **SIL OFL 1.1** | Títulos |
| Fuente Inter (Regular, Medium, SemiBold) | Inter Project, vía @expo-google-fonts 0.4.2 | **SIL OFL 1.1** | Texto e interfaz |
| Fuente Montserrat (Bold) | The Montserrat Project Authors, github.com/JulietaUla/Montserrat (master, SHA-256 `bc6e8549…ec61`) | **SIL OFL 1.1** | Nombre del logo |
| AndroidX Paging (runtime, compose) | 3.3.6 | Apache-2.0 | Listas de miles de libros |
| jsoup | 1.23.2 | MIT | HTML/XHTML (EPUB, HTML, FB2) |
| PdfBox-Android | 2.0.27.0 | Apache-2.0 | Texto de PDF |
| Bouncy Castle (bcprov, bcpkix, bcutil jdk15to18) | 1.86 (forzada) | Bouncy Castle Licence (tipo MIT) | Dependencia de PdfBox-Android (PDF cifrados) |
| Google ML Kit Text Recognition (modelo latino integrado) | 16.0.1 | **Términos de ML Kit (Google), gratuito, código cerrado** | OCR local de PDF escaneados (D-013) |
| Google Play services base/basement y Tasks (transitivas de ML Kit) | según ML Kit 16.0.1 | Términos de Google | Requeridas por ML Kit |

Solo en pruebas (no se distribuyen): JUnit 4.13.2 (EPL-1.0), kotlin-test (Apache-2.0),
AndroidX Test Runner 1.6.2, Ext JUnit 1.2.1 y Test Services 1.5.0 (Apache-2.0), Compose UI Test (Apache-2.0).

Herramientas de compilación (no se distribuyen): Gradle 8.14.3, Android Gradle Plugin 8.13.2, KSP 2.3.13 y Room compiler 2.8.4 (Apache-2.0).

Servicios en línea opcionales (no se distribuyen con la app): Open Library (datos CC0) y Google Books
(solo en búsqueda manual, con atribución). Ver D-016.

## Herramientas de desarrollo (no van en el APK)

Usadas solo en CI (`myvoice-export.yml`) para convertir el modelo de KB My Voice, con versiones fijas:

| Herramienta | Versión | Licencia |
|---|---|---|
| csukuangfj/pocket-tts-onnx-export | commit `f075c00` | MIT |
| kyutai-labs/pocket-tts (código de referencia) | commit `d64f7e0` | MIT (código); pesos CC-BY-4.0 (ver MODEL_LICENSES) |
| PyTorch (CPU) | 2.8.0 | BSD-3-Clause |
| onnx / onnxruntime / onnxscript | 1.19.1 / 1.24.4 / 0.7.2 | Apache-2.0 / MIT / MIT |
| sherpa-onnx (Python) | 1.13.6 | Apache-2.0 |

## Candidatas evaluadas, no incluidas

| Componente | Licencia | Motivo |
|---|---|---|
| ONNX Runtime Android 1.32.0 | MIT | Opción C de D-001 |
| Readium Kotlin Toolkit 3.4.0 | BSD-3-Clause | No necesario para narrar EPUB (D-014); posible para el lector visual |
| tesseract4android | Apache-2.0 | Solo en JitPack (repositorio no aprobado); ver D-013 |
| Coil 3.3.x | Apache-2.0 | No necesario: caché de portadas propia (`CoverImages`) |
| DataStore 1.2.x | Apache-2.0 | Posible para ajustes (fase 4) |

Las versiones de esta tabla son las estables verificadas en los repositorios Maven el 2026-12-02;
se confirman al incorporarlas.
