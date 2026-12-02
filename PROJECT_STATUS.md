# Estado del proyecto — KB-PLAYBOOK

**Última actualización:** 2026-12-02 · **Fase activa:** 0 (auditoría y viabilidad) · **Rama:** `claude/serene-galileo-gxbtyp`

## Auditoría inicial (0.1)
El repositorio `castrolabia-code/kb-playbook` estaba **vacío** (sin commits) al empezar la sesión del
2026-12-02: no había código, recursos ni dependencias previas. Todo lo actual es nuevo.

## Resumen
- Fase 0 **implementada**; espera la evidencia de CI y la aceptación del propietario.
- D-001 orientado (2026-12-02): motor neuronal **integrado en la misma app**, sin pasos extra para el usuario. Falta decidir, antes de publicar, si la app será de código abierto GPL-3.0 o cerrada con fonemizador propio.

## Estado por función
Estados: Pendiente · En desarrollo · Implementada · Probada · Experimental · Bloqueada.

| Área | Función | Estado | Evidencia o nota |
|---|---|---|---|
| Base | Proyecto Gradle multi-módulo | **Probada** | Compilación local verde (ver `TEST_REPORT.md`) |
| Base | CI en GitHub Actions | Implementada | Pendiente la primera ejecución verde |
| Texto | Normalizador | **Probada** | 6 pruebas unitarias |
| Texto | Segmentador de oraciones (es) | **Probada** | 11 pruebas unitarias |
| Texto | Plan de narración con `TextPosition` | **Probada** | 2 pruebas unitarias |
| Voz | Interfaz multimotor `TtsEngine` | Implementada | — |
| Voz | TTS del sistema Android | Implementada | Prueba instrumentada en CI; narración audible pendiente en un dispositivo real |
| Voz | Motor neuronal integrado (sherpa-onnx + Piper) | Pendiente | Fase 1; licencia de publicación según D-001 |
| Voz | Síntesis a archivo (base de la caché) | Implementada | Sin prueba todavía (fase 1) |
| Diseño | Paleta y temas premium, oscuro, claro y sepia | Implementada | Selector de tema pendiente (fase 4) |
| Diseño | Emblema, icono adaptativo y monocromático, splash | Implementada | Variantes horizontal y compacta del logo pendientes (fase 4) |
| UI | Pantalla de diagnóstico de narración | Implementada | Captura en CI |
| UI | Home, Library, Player, Voice Lab, Settings, mini reproductor | Pendiente | Fases 3 a 5 |
| Documentos | EPUB, PDF, TXT, DOCX, HTML, FB2, OCR | Pendiente | Fase 2 |
| Audio | Caché, Media3, Smart Resume | Pendiente | Fases 1 y 5 |
| Resto | Cover Finder, modos, Android Auto, MP3, ambientales, listas, respaldos, estadísticas, Recap, My Voice | Pendiente | Fases 3 a 8 |

## Decisiones pendientes del propietario
1. **D-001 (antes de publicar)**: app de código abierto GPL-3.0 (A) o cerrada con fonemizador propio (C). La opción B (dos apps) quedó descartada por la experiencia de usuario.

## Próxima acción
1. Confirmar CI verde y adjuntar la evidencia (captura e informe TTS) en `TEST_REPORT.md`.
2. Que el propietario revise la fase 0, decida D-001 y autorice la fase 1.
3. Que el propietario pruebe la narración audible en su teléfono (criterio 0.10).

## Para retomar en una sesión nueva
- Clonar `castrolabia-code/kb-playbook` y trabajar en la rama indicada arriba.
- SDK local: instalar `cmdline-tools` desde `dl.google.com` y luego `platforms;android-36` y `build-tools;36.0.0` (ver `BUILD_INSTRUCTIONS.md`).
