# Registro de decisiones — KB-PLAYBOOK

Cada decisión relevante queda registrada con contexto, alternativas y estado. Las marcadas como
**PENDIENTE DEL PROPIETARIO** no se resuelven en silencio: el trabajo continúa por caminos que no las prejuzgan.

---

## D-001 · Licencia de la cadena neuronal de voz (espeak-ng, GPL-3.0) — **ORIENTACIÓN DEFINIDA; LICENCIA DE PUBLICACIÓN PENDIENTE**

**Indicación del propietario (2026-12-02):** "quiero que para el usuario sea lo mejor posible, de la
mejor calidad, y que no tenga que andar haciendo cosas raras que no entienda".

**Resolución técnica.** Se descarta la opción B (dos apps), porque obliga al usuario a instalar y
configurar un segundo motor. El motor neuronal se integra **dentro de KB-PLAYBOOK**: una sola app, voces
descargables desde Voice Lab con un toque y la mejor calidad disponible (sherpa-onnx + voces VITS/Piper,
más Kokoro si supera la escucha ciega). El fonemizador queda detrás de una interfaz propia
(`Phonemizer`), para poder reemplazar espeak-ng sin tocar el resto.

**Queda pendiente del propietario, antes de la primera publicación (fase 10):** publicar como
**código abierto GPL-3.0** (opción A: sin trabajo extra; la app se puede vender igual) o mantenerla
**cerrada** reemplazando espeak-ng por un fonemizador propio (opción C: trabajo adicional y validación
de calidad). Mientras no haya publicación, las compilaciones de desarrollo no obligan a nada.

Nota: el repositorio `castrolabia-code/kb-playbook` es hoy **público** en GitHub.

### Análisis original

**Contexto.** Todas las vías neuronales locales evaluadas que producen español (voces Piper/VITS y
Kokoro ejecutadas con sherpa-onnx, o con Piper directamente) convierten texto en fonemas con
**espeak-ng**, licenciado **GPL-3.0**. sherpa-onnx (Apache-2.0) incluye espeak-ng en su biblioteca nativa
para esos modelos. Piper movió su desarrollo a `OHF-Voice/piper1-gpl` y cambió su licencia a GPL-3.0;
el repositorio MIT original `rhasspy/piper` quedó archivado en 2025. Distribuir un APK que enlaza
espeak-ng implica, en la interpretación habitual, distribuir la app completa bajo GPL-3.0 con su código
fuente. Esto no impide venderla, pero cualquiera podría recompilarla gratis.

**Alternativas.**

| Opción | Descripción | Ventajas | Costos y riesgos |
|---|---|---|---|
| **A** | Publicar KB-PLAYBOOK completa como GPL-3.0 (código abierto) e integrar sherpa-onnx dentro de la app. | Lo más simple técnicamente; un único APK; síntesis PCM en proceso (visualizadores y caché directos). | El código de la app queda abierto. El modelo PRO pierde exclusividad: se puede vender, pero no impedir compilaciones libres. |
| **B** (recomendada) | App principal propietaria. Motor neuronal en una **app separada y abierta (GPL-3.0)**, "KB Voice Engine", que se registra como servicio TTS estándar de Android. KB-PLAYBOOK la usa mediante la API pública `TextToSpeech`, sin enlazar código GPL. | Mantiene la app principal cerrada. El motor también sirve a otras apps. `synthesizeToFile` entrega audio PCM/WAV, suficiente para la caché, los visualizadores reales y la exportación MP3. | Dos apps para publicar y mantener; el usuario instala el motor aparte (la app lo guía). Más latencia que en proceso, que el búfer compensa. Conviene una revisión legal antes de publicar. |
| **C** | App propietaria con un **fonemizador propio para español** (escrito desde cero, sin GPL) que alimente modelos VITS/Piper mediante ONNX Runtime (MIT). | Todo en un APK y sin GPL. | Mucho trabajo y riesgo de calidad: los modelos se entrenaron con la salida exacta de espeak-ng y cualquier diferencia degrada la pronunciación. Cubriría solo español al principio. |

**Recomendación.** B como camino comercial principal; C como línea de investigación a largo plazo para
el español. A solo si el propietario prefiere publicar el proyecto como código abierto.

**Mientras tanto.** La interfaz `TtsEngine` ya abstrae el motor. La fase 1 avanza con el motor del
sistema Android (sin problema de licencia). La integración neuronal se prototipa en un módulo
experimental, aislado y excluido del build de release, para medir el factor de tiempo real (RTF) sin
comprometer la licencia de la app hasta que el propietario decida.

---

## D-002 · Versiones de la cadena de herramientas

- **Gradle 8.14.3, AGP 8.13.2, Kotlin 2.3.21, Compose BOM 2026.06.01 (Compose 1.11.4, Material3 1.4.0), compileSdk/targetSdk 36, minSdk 29.**
- Se probó la BOM 2026.09.00: exige AGP ≥ 9.1 y compileSdk 37. La migración a AGP 9 (Kotlin integrado, nuevo DSL) se hará en una fase dedicada, con CI verde, y no mezclada con trabajo funcional.
- Política: versiones estables con al menos dos semanas de publicación, verificadas contra Google Maven y Maven Central. Lint no avisa de versiones nuevas (`lint.xml`); las actualizaciones se hacen a propósito y se registran aquí.

## D-003 · Modularización inicial reducida

Se crean solo los módulos que hoy tienen código real: `app`, `core-model`, `core-design`, `engine-text`,
`engine-tts`. Los demás de la propuesta (§24) se agregan cuando su fase los necesite, para evitar
módulos vacíos. Las reglas de dependencia están en `ARCHITECTURE.md`.

## D-004 · Posición de lectura textual

`TextPosition(chapterIndex, segmentIndex, charOffset)` es la posición canónica. El tiempo de audio es
derivado y nunca la fuente de verdad para documentos sintetizados. El segmentador es determinista, para
que las claves de la caché de audio sean estables.

## D-005 · Sin copia de seguridad automática de Android

`allowBackup=false` y reglas de extracción que excluyen todo. Los respaldos serán explícitos y
controlados por el usuario (fase 7), para no subir a la nube datos de lectura sin consentimiento.

## D-006 · Tipografía provisoria

Hasta la fase 4 se usan las familias del sistema (Serif para títulos, Sans para el cuerpo), sin incluir
fuentes externas. La fuente de marca se elegirá entre fuentes con licencia OFL verificada.

## D-007 · Fase 0 incluye una pantalla funcional mínima

Para no mostrar "botones falsos", la única pantalla de la fase 0 es un **diagnóstico real de narración**:
lista los motores TTS instalados, sus voces, segmenta texto con `engine-text` y lo narra con resaltado
del segmento actual. Las cinco secciones (Home, Library, Player, Voice Lab, Settings) aparecerán cuando
tengan función real.
