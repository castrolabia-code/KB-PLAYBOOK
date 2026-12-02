# Licencias de modelos de voz y recursos — KB-PLAYBOOK

Regla del proyecto: **ningún modelo, voz, fuente, imagen ni sonido se incluye o se ofrece para descargar
sin una licencia verificada en su fuente primaria** (MODEL_CARD, LICENSE o ficha oficial). Una
descarga gratuita no implica permiso de uso comercial.

## Estado actual

**La app no incluye ni descarga ningún modelo neuronal en la fase 0.**

| Recurso | Uso | Licencia | Fuente primaria verificada | Estado |
|---|---|---|---|---|
| Emblema e icono de KB-PLAYBOOK | Icono, pantalla de inicio | Original de Castro Labs | Creado en este repositorio (vectores propios) | Incluido |
| Voces del TTS del sistema | Narración | Del proveedor del motor instalado por el usuario | No se redistribuyen | Usadas por API |

## Candidatos a verificar (fase 1)

| Voz o modelo | Idioma | Licencia informada | Verificación |
|---|---|---|---|
| Piper `es_MX-claude-high` | es-MX | Apache-2.0 según un listado de terceros | **Pendiente**: leer MODEL_CARD en `rhasspy/piper-voices` |
| Piper `es_MX-ald-medium` | es-MX | Unlicense según un listado de terceros | **Pendiente** |
| Piper `es_AR-daniela-high` | es-AR | Sin dato | **Pendiente** |
| Piper `es_ES-davefx-medium`, `es_ES-sharvard-medium` y otras | es-ES | Sin dato | **Pendiente** |
| Kokoro-82M (voces en español) | es | Pesos Apache-2.0 | **Pendiente** confirmar los nombres de voz y su calidad |
| espeak-ng (fonemizador) | — | GPL-3.0 | Ver D-001 en `DECISIONS.md` |

Nota de entorno: el host `huggingface.co` no está permitido en el entorno de esta sesión. Para leer
las MODEL_CARD en la fase 1 hay que habilitarlo o verificarlas desde CI.

## Plantilla de registro por voz

```
- id: es_MX-ejemplo-medium
  motor: sherpa-onnx (vits)
  version_modelo: <commit o hash>
  sha256: <hash del .onnx>
  licencia: <SPDX>
  fuente_licencia: <URL de la MODEL_CARD>
  dataset: <nombre y licencia del dataset>
  uso_comercial: si | no | condicionado (<condición>)
  atribucion_requerida: <texto>
  verificado_por: <sesión o fecha>
```
