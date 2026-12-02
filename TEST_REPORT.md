# Informe de pruebas — KB-PLAYBOOK

## Ejecuciones registradas

### 2026-12-02 · sesión de desarrollo en la nube (Linux x86_64, OpenJDK 21.0.13, Android SDK 36)

| Comando | Código de salida | Resultado |
|---|---|---|
| `./gradlew :engine-text:test` | 0 | 19 pruebas, 0 fallas, 0 errores, 0 omitidas |
| `./gradlew assembleDebug assembleDebugAndroidTest test lint` | 0 | BUILD SUCCESSFUL; lint: 0 problemas en `app`, `core-design` y `engine-tts` |
| `./gradlew bundleRelease` | 0 | AAB sin firmar de 3 185 815 bytes |

Durante el desarrollo fallaron y se corrigieron:
1. Error de compilación en Kotlin (`in` sobre `ConcurrentHashMap`, KT-18053) → se usa `containsKey`.
2. La BOM de Compose 2026.09.00 exige AGP ≥ 9.1 y compileSdk 37 → se usa 2026.06.01 (D-002).
3. AAPT no resolvió `mipmap/ic_launcher` al mover el icono a `mipmap-anydpi` → se mantiene `-v26` y se suprime el aviso de lint, que es falso.
4. Maven Central respondió HTTP 429 una vez → se reintentó.

### CI (GitHub Actions)
Pendiente: completar con enlace, jobs y artefactos de la primera ejecución.

## Matriz de pruebas obligatorias (§29)

| Prueba | Tipo | Estado |
|---|---|---|
| Segmentación de texto en español (abreviaturas, diálogos, siglas, decimales, oraciones largas) | Automatizada (JVM) | **Ejecutada y aprobada** |
| Normalización (NFC, guiones de corte, párrafos, filtro desactivable) | Automatizada (JVM) | **Ejecutada y aprobada** |
| Determinismo del plan de narración | Automatizada (JVM) | **Ejecutada y aprobada** |
| Arranque de la app en API 29 y 35 | Automatizada (emulador de CI) | Pendiente de la primera ejecución |
| Narración audible con voz en español | Requiere hardware | Pendiente (propietario) |
| PDF con texto, escaneado, columnas, encabezados | Automatizada | Pendiente (fase 2) |
| EPUB con capítulos, imágenes, notas, caracteres especiales | Automatizada | Pendiente (fase 2) |
| Libros de más de 500 páginas | Automatizada | Pendiente (fase 1, texto sintético) |
| DOCX, HTML, FB2, MP3, M4B, dañados, protegidos, duplicados | Automatizada | Pendiente (fase 2) |
| Biblioteca con 5.000+ registros | Automatizada | Pendiente (fase 3) |
| Interrupción de síntesis, cambio de narrador o velocidad, restauración de progreso | Automatizada | Pendiente (fase 1) |
| Modo avión, sin almacenamiento, descargas interrumpidas, pérdida de conexión | Automatizada | Pendiente (fases 1 y 3) |
| Cierre inesperado, reinicio, orientación, pantalla bloqueada, reproducción prolongada | Automatizada o hardware | Pendiente (fase 5) |
| Exportación MP3, restauración de respaldos | Automatizada | Pendiente (fase 7) |
| Batería, temperatura, Bluetooth real, Android Auto físico | Requiere hardware | Pendiente |
