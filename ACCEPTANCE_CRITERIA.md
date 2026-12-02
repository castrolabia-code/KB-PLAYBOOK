# Criterios de aceptación — KB-PLAYBOOK

Cada criterio es verificable. Evidencia válida: ejecución de CI (enlace y nombre del job), informe JUnit,
captura real del emulador o del dispositivo, o medición registrada con su comando. "Requiere hardware"
significa que no puede cerrarse solo en CI.

## Fase 0 — Auditoría y viabilidad

| # | Criterio | Evidencia |
|---|---|---|
| 0.1 | Repositorio auditado y estado inicial documentado | `PROJECT_STATUS.md` |
| 0.2 | Arquitectura modular definida, con reglas de dependencia | `ARCHITECTURE.md` |
| 0.3 | Motores de voz comparados con criterios y ponderación; licencias analizadas | `VOICE_ENGINE_COMPARISON.md`, `MODEL_LICENSES.md`, `DECISIONS.md` D-001 |
| 0.4 | Proyecto Android compila: APK debug y AAB release sin firmar | Job `build` de CI y artefactos |
| 0.5 | Pruebas unitarias del motor de texto pasan | Resumen JUnit del job `build` |
| 0.6 | Lint de Android sin problemas | Job `build` (`abortOnError=true`) y `lint-results-*.xml` |
| 0.7 | La app arranca en emulador API 29 (mínimo) y API 35, muestra la marca y el diagnóstico | Job `instrumented` y captura `01_diagnostico_inicio.png` |
| 0.8 | Se informa el estado real del TTS del sistema en el emulador | `tts_report.txt` del job `instrumented` |
| 0.9 | Documentación base de la §30 creada | Archivos en la raíz del repositorio |
| 0.10 | Narración audible con la pantalla de diagnóstico | **Requiere hardware**: prueba manual del propietario (ver `TEST_REPORT.md`) |

## Fase 1 — Motor de narración

| # | Criterio |
|---|---|
| 1.1 | Narrar un texto sintético de más de 500 páginas de principio a fin sin cortes de más de 300 ms entre segmentos en caché (medido con marcas de tiempo de Media3) |
| 1.2 | Tiempo hasta la primera palabra ≤ 2 s con el TTS del sistema en el emulador de referencia |
| 1.3 | Cambio de voz o de velocidad: invalida solo los segmentos futuros afectados (prueba unitaria de las claves de caché) |
| 1.4 | Smart Resume: cerrar el proceso a mitad de un segmento y reanudar dentro de ese segmento (prueba instrumentada) |
| 1.5 | La caché respeta su límite y nunca borra originales (prueba unitaria e instrumentada) |
| 1.6 | Prototipo neuronal: RTF medido y registrado en `PERFORMANCE_REPORT.md` (emulador más al menos un dispositivo real) |

### Estado al 2026-12-02 (evidencia en `TEST_REPORT.md`)

| # | Estado |
|---|---|
| 1.1 | **Parcial**: preparación de 500 páginas ✅ (89 ms); narración continua sin faltas de búfer en emulador ✅; narración audible de un libro largo, pendiente (fase 2, con libros reales) |
| 1.2 | **Pendiente** de medición explícita; el primer segmento neuronal se sintetiza en 0,27 a 0,43 s en el emulador |
| 1.3 | ✅ Claves de caché por voz, modelo, parámetros y texto (JVM); la velocidad no invalida la caché |
| 1.4 | ✅ Smart Resume en API 29 y 35 |
| 1.5 | ✅ Límite LRU, libros fijados, nunca borra originales (JVM) |
| 1.6 | **Parcial**: servidor ✅ y emulador ✅; dispositivo real pendiente (requiere el teléfono del propietario) |
