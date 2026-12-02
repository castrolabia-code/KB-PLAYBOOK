# KB-PLAYBOOK
### Smart Audiobook Player — by Castro Labs

Plataforma personal de audiolibros para Android: importa libros digitales, los narra con voces
neuronales y los reproduce con la experiencia de un reproductor musical premium. Funciona sin conexión,
sin cuentas, sin publicidad y sin suscripciones.

> **Estado: fase 0 (auditoría y viabilidad).** Hoy la app es una compilación de diagnóstico: valida el
> motor de voz del sistema y el motor de texto propio. Todavía **no** importa libros ni incluye el
> reproductor. Ver [`PROJECT_STATUS.md`](PROJECT_STATUS.md).

## Qué funciona hoy

- Arranque con la identidad negro y dorado, emblema vectorial original e icono adaptativo y monocromático.
- Diagnóstico de narración: lista los motores TTS instalados y sus voces (prioriza el español), segmenta el texto con reglas para español y lo narra resaltando el segmento actual, con velocidad y tono ajustables.
- Motor de texto (`engine-text`): normalización y segmentación con 19 pruebas unitarias.
- CI en GitHub Actions: compilación, pruebas, lint, APK debug, AAB sin firmar y prueba en emulador.

## Descargar el APK de prueba

GitHub → pestaña **Actions** → ejecución más reciente de `ci` → artefacto **KB-PLAYBOOK-debug-apk**.
Es una compilación debug (paquete `com.castrolabs.kbplaybook.dev`), instalable junto a una futura versión comercial.

## Documentación

| Documento | Contenido |
|---|---|
| [docs/MASTER_PROMPT.md](docs/MASTER_PROMPT.md) | Especificación completa del producto |
| [PROJECT_STATUS.md](PROJECT_STATUS.md) | Estado de cada función y próximos pasos |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Módulos, flujos y reglas |
| [DECISIONS.md](DECISIONS.md) | Decisiones técnicas y las pendientes del propietario |
| [ROADMAP.md](ROADMAP.md) · [ACCEPTANCE_CRITERIA.md](ACCEPTANCE_CRITERIA.md) | Fases y criterios verificables |
| [VOICE_ENGINE_COMPARISON.md](VOICE_ENGINE_COMPARISON.md) · [MODEL_LICENSES.md](MODEL_LICENSES.md) | Motores de voz y licencias |
| [BUILD_INSTRUCTIONS.md](BUILD_INSTRUCTIONS.md) | Cómo compilar en CI o localmente |
| [TEST_REPORT.md](TEST_REPORT.md) · [PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md) | Evidencia de pruebas y rendimiento |
| [SECURITY.md](SECURITY.md) · [PRIVACY_POLICY.md](PRIVACY_POLICY.md) | Seguridad y privacidad |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | Dependencias y licencias |
| [USER_MANUAL.md](USER_MANUAL.md) | Manual de usuario |
| [KNOWN_ISSUES.md](KNOWN_ISSUES.md) · [CHANGELOG.md](CHANGELOG.md) | Limitaciones y cambios |
| [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md) · [GOOGLE_PLAY_CHECKLIST.md](GOOGLE_PLAY_CHECKLIST.md) | Publicación |

## Licencia

Por definir por el propietario (ver D-001 en `DECISIONS.md`). Hasta entonces: © Castro Labs, todos los derechos reservados.
