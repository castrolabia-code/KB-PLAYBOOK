# Licencias de modelos de voz y recursos — KB-PLAYBOOK

Regla del proyecto: **ningún modelo, voz, fuente, imagen ni sonido se incluye o se ofrece para descargar
sin una licencia leída en su fuente primaria** (MODEL_CARD, LICENSE o ficha oficial). Una descarga
gratuita no implica permiso de uso comercial.

## Recursos incluidos en el APK

| Recurso | Licencia | Fuente |
|---|---|---|
| Emblema e iconos de KB-PLAYBOOK | Original de Castro Labs | Vectores propios de este repositorio |
| Portadas tipográficas generadas | Original de Castro Labs | Generadas por la app a partir del título y el autor |
| Fuentes Cormorant Garamond e Inter | SIL OFL 1.1 | `LICENSE_FONT` de los paquetes @expo-google-fonts; copiadas en `core-design/src/main/assets/licenses/` |
| sherpa-onnx 1.13.6 (bibliotecas nativas y API Kotlin) | Apache-2.0 | https://github.com/k2-fsa/sherpa-onnx |
| ONNX Runtime (incluido en el AAR de sherpa-onnx) | MIT | https://github.com/microsoft/onnxruntime |
| espeak-ng (enlazado en sherpa-onnx para fonemizar) | **GPL-3.0** | https://github.com/espeak-ng/espeak-ng · ver D-001 |

## Paquetes de voz descargables (no van dentro del APK)

Se descargan a pedido desde las releases oficiales de sherpa-onnx (`tts-models`). Cada paquete se
verifica con SHA-256 antes de instalarse. La licencia se leyó en el `MODEL_CARD` o `LICENSE` incluido en
el propio paquete, descargado el 2026-12-02.

| Voz (id) | Paquete | Tamaño | SHA-256 | Licencia de datos (MODEL_CARD) | Modelo base | Uso comercial |
|---|---|---|---|---|---|---|
| Daniela · Argentina (`daniela`) | `vits-piper-es_AR-daniela-high` | 115,6 MB | `71cbf6b7…fb4fb6` | CC BY-SA 4.0 (OpenSLR 61) | Ajustada desde Piper **en_US lessac high** | **Restringido** |
| Claude · México (`claude`) | `vits-piper-es_MX-claude-high` | 67,2 MB | `ec33fb68…dd7b` | Apache-2.0 (HirCoir/Piper-TTS-Spanish) | **No documentado** en la ficha | **Sin verificar** |
| Ald · México (`ald`) | `vits-piper-es_MX-ald-medium` | 67,2 MB | `c60cf7bc…b6` | Unlicense | Ajustada desde davefx (que viene de lessac) | **Restringido** |
| Davefx · España (`davefx`) | `vits-piper-es_ES-davefx-medium` | 67,2 MB | `a3f6beb5…b22` | CC0 (NabuCasa) | Ajustada desde Piper **en_US lessac medium** | **Restringido** |
| Supertonic 3: 10 estilos, Femenina F1–F5 y Masculina M1–M5 (`supertonic-*`) | `sherpa-onnx-supertonic-3-tts-int8-2026-05-11` | 128,8 MB | `82fa96f9…c427` | Modelo: **OpenRAIL-M** (Supertone Inc.); código MIT (LICENSE y README del paquete) | Propio de Supertone | **Con condiciones** (restricciones de uso responsable de OpenRAIL-M) |
| Miro · España (`miro`) | `vits-piper-es_ES-miro-high` | 67,2 MB | `15c7593c…2db` | **CC BY-NC-SA 4.0** (README del paquete) | OpenVoiceOS pt-PT miro, datos sintéticos | **Restringido** (no comercial) |
| Dora, Alex, Santa · Español (`kokoro-*`) | `kokoro-int8-multi-lang-v1_0` | 132,4 MB | `72c34723…0653` | Apache-2.0 (LICENSE del paquete; ficha de hexgrad/Kokoro-82M) | Kokoro-82M (pesos Apache-2.0) | **Permitido** |

### KB My Voice (clonación; publicación pendiente, D-030)

| Paquete | Origen | Licencia | Uso comercial |
|---|---|---|---|
| `kb-myvoice-es` (Pocket TTS español, int8) | Pesos `kyutai/pocket-tts` `languages/spanish/model.safetensors` (rev. `3e82814a`) y tokenizador `kyutai/pocket-tts-without-voice-cloning` (rev. `4e1e0a3e`), convertidos en CI | **CC-BY-4.0** (ficha del modelo; corrección en el CHANGELOG de sherpa-onnx #4250). Atribución a Kyutai en el README del paquete y en la app | **Permitido con atribución**; Kyutai pide no clonar voces sin consentimiento (la app exige consentimiento explícito). Los términos de acceso de Hugging Face los revisa el propietario antes de publicar |

El paquete no contiene voces: la referencia la graba cada usuario en su teléfono.

Evaluado y no incluido: `vits-piper-es_ES-sharvard-medium` (CC BY 3.0, derivada de lessac) y
`vits-piper-es_ES-carlfm-x_low` (calidad baja).

### Por qué "Restringido": el corpus Lessac
La voz base de Piper `en_US lessac` se entrenó con el corpus Lessac del Blizzard Challenge 2013. Su
licencia (CSTR, Universidad de Edimburgo) limita el uso a **investigación no comercial**. La propia
`MODEL_CARD` de lessac cita esa licencia. Las voces españolas ajustadas desde lessac (daniela, davefx, ald)
heredan, en una lectura prudente, esa restricción, aunque sus datos en español sean libres. No es
asesoramiento legal: para uso comercial habría que consultar a un abogado o pedir permiso a CSTR/Lessac.

**Consecuencia práctica:**
- En las compilaciones de desarrollo todas las voces están disponibles para evaluarlas.
- En Voice Lab cada voz muestra su situación ("Solo uso personal y pruebas", "Uso comercial permitido", etc.).
- Supertonic 3 **no usa espeak-ng**, así que no arrastra la GPL de D-001. Su licencia OpenRAIL-M permite uso comercial
  y obliga a trasladar sus restricciones de uso al usuario final (términos de uso de la app).
- **Antes de publicar** (fase 10), el catálogo comercial debe quedar limitado a voces con uso comercial
  permitido o condicionado (hoy Supertonic 3 y Kokoro), o a voces Piper reentrenadas desde un modelo base con licencia libre. La
  arquitectura ya permite cambiar el catálogo sin tocar el código del motor.

## Plantilla de registro por voz

```
- id: es_MX-ejemplo-medium
  motor: sherpa-onnx (vits)
  url: <URL HTTPS>
  sha256: <hash del .tar.bz2>
  licencia_datos: <SPDX>
  modelo_base: <nombre y licencia>
  fuente_licencia: <MODEL_CARD/LICENSE>
  uso_comercial: permitido | condicionado | restringido | sin_verificar
  atribucion: <texto>
  verificado: <fecha>
```
