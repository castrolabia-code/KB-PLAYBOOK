# Avisos de terceros — KB-PLAYBOOK

Dependencias incluidas en la compilación de la fase 0. Todas son de código abierto con licencias
compatibles con la distribución comercial.

| Componente | Versión | Licencia | Uso |
|---|---|---|---|
| Kotlin stdlib | 2.3.21 | Apache-2.0 | Lenguaje |
| kotlinx.coroutines | 1.10.2 | Apache-2.0 | Concurrencia |
| AndroidX Core KTX | 1.17.0 | Apache-2.0 | Utilidades Android |
| AndroidX Core SplashScreen | 1.0.1 | Apache-2.0 | Pantalla de inicio |
| AndroidX Activity Compose | 1.12.4 | Apache-2.0 | Integración Compose |
| AndroidX Lifecycle (runtime-compose, viewmodel-compose) | 2.10.0 | Apache-2.0 | Ciclo de vida y ViewModel |
| Jetpack Compose (BOM) | 2026.06.01 (UI 1.11.4, Material3 1.4.0) | Apache-2.0 | Interfaz |

Solo en pruebas (no se distribuyen): JUnit 4.13.2 (EPL-1.0), kotlin-test (Apache-2.0),
AndroidX Test Runner 1.6.2 y Ext JUnit 1.2.1 (Apache-2.0), Compose UI Test (Apache-2.0).

Herramientas de compilación (no se distribuyen): Gradle 8.14.3 (Apache-2.0), Android Gradle Plugin 8.13.2 (Apache-2.0).

## Candidatas evaluadas, no incluidas

| Componente | Licencia | Motivo |
|---|---|---|
| sherpa-onnx 1.13.6 | Apache-2.0 (incluye espeak-ng GPL-3.0) | Pendiente de D-001 |
| ONNX Runtime Android 1.32.0 | MIT | Opción C de D-001 |
| Readium Kotlin Toolkit 3.4.0 | BSD-3-Clause | Candidata para EPUB (fase 2) |
| PdfBox-Android 2.0.27.0 | Apache-2.0 | Candidata para PDF (fase 2) |
| ML Kit Text Recognition 16.0.1 | Términos de Google ML Kit (gratuito, binario cerrado) | Candidata para OCR (fase 2); comparar con Tesseract (Apache-2.0) |
| Coil 3.3.x | Apache-2.0 | Candidata para portadas (fase 3) |
| Room 2.8.x, Media3 1.10.x, WorkManager 2.11.x, DataStore 1.2.x | Apache-2.0 | Fases 1 a 5 |

Las versiones de esta tabla son las estables verificadas en los repositorios Maven el 2026-12-02;
se confirman al incorporarlas.
