# Informe de rendimiento — KB-PLAYBOOK

**No hay mediciones de rendimiento en tiempo de ejecución todavía.** Este documento registra solo
valores medidos, con su comando y su entorno.

## Tamaños de compilación (medidos)

| Artefacto | Tamaño | Entorno | Comando |
|---|---|---|---|
| `app-debug.apk` (sin minificar; incluye Compose completo) | 29 251 515 bytes (~27,9 MiB) | Sesión de desarrollo, 2026-12-02 | `./gradlew assembleDebug` |
| `app-release.aab` (R8 y recursos reducidos, sin firmar) | 3 185 815 bytes (~3,0 MiB) | Sesión de desarrollo, 2026-12-02 | `./gradlew bundleRelease` |

El tamaño de descarga real de Play será menor que el AAB (APK divididos por dispositivo).

## Pendiente de medir (fase 1 en adelante)

| Métrica | Método previsto |
|---|---|
| Tiempo de apertura en frío | Macrobenchmark `StartupTimingMetric` en el emulador de CI (referencial) y en un dispositivo real |
| Tiempo hasta la primera palabra | Marca de tiempo de `onStart` del primer segmento menos la de la acción del usuario |
| RTF por motor y voz | `tiempo_síntesis / duración_WAV` sobre un corpus sintético fijo |
| Memoria pico | PSS con `dumpsys meminfo` durante la síntesis |
| Batería y temperatura | Solo en dispositivo real (requiere hardware) |
| Biblioteca de 5.000+ libros | Inserción y consulta en Room con datos sintéticos; tiempo de scroll con JankStats |
