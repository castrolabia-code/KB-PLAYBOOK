# KB-PLAYBOOK — instrucciones permanentes para sesiones de Claude Code

Proyecto de Castro Labs: app Android de audiolibros con narración neuronal. Responder siempre en
**español** (el propietario usa voseo rioplatense).

## Antes de editar
Leer `docs/MASTER_PROMPT.md` (especificación), `PROJECT_STATUS.md`, `DECISIONS.md`, `ARCHITECTURE.md`,
`ROADMAP.md` y `ACCEPTANCE_CRITERIA.md`.

## Reglas
- Una fase por vez. Cerrar una fase requiere sus criterios cumplidos, evidencia de CI y la aceptación explícita del propietario.
- Las decisiones marcadas **PENDIENTE DEL PROPIETARIO** en `DECISIONS.md` no se resuelven por cuenta propia.
- Sin botones falsos, mocks presentados como producto, pruebas omitidas ni resultados inventados. Registrar comandos, códigos de salida y fallas.
- Dependencias: versión estable verificada en su repositorio Maven y licencia registrada en `THIRD_PARTY_NOTICES.md` antes de agregarlas. Ningún modelo de voz sin licencia verificada en `MODEL_LICENSES.md`.
- Nada de claves, keystores ni secretos en el repositorio. No publicar, contratar ni activar servicios pagos sin autorización.
- La verificación se hace en GitHub Actions (el propietario prefiere no usar su PC).
- Textos de UI en `res/values*/strings.xml` (ES por defecto, EN en `values-en`).

## Al terminar una sesión
Actualizar `PROJECT_STATUS.md`, `TEST_REPORT.md` y `CHANGELOG.md`, e informar: cambios, archivos, evidencia, limitaciones y próxima acción.

## Entorno de la nube
- Android SDK: no viene preinstalado; se instala desde `dl.google.com` (host permitido en el entorno "nuclear-age").
- Maven Central puede responder 429 de forma esporádica: reintentar.
- `huggingface.co` no está permitido (ver KI-007).
