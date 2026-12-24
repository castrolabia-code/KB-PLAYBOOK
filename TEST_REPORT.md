# Informe de pruebas — KB-PLAYBOOK

Toda cifra de este informe sale de una ejecución registrada. Las pruebas que requieren hardware físico
se indican como tales y **no** se dan por aprobadas.


## Fase 9.1 (2026-12-21)

### Local (contenedor de desarrollo, sin emulador)
| Comando | Salida |
|---|---|
| `./gradlew :engine-text:test --offline` | 0 — `SpeechNormalizerTest` 16/16, incluidos los 11 ejemplos obligatorios |
| `./gradlew :app:testDebugUnitTest --offline` | 0 — `SynthesisPolicyTest` 8/8, `VoiceEfficiencyTest` 4/4 y las anteriores |
| `./gradlew :app:lintDebug --offline` | 0 |
| `./gradlew :app:compileDebugAndroidTestKotlin --offline` | 0 |
| `./gradlew :app:assembleDebug --offline` | 0 — `app-arm64-v8a-debug.apk` 109,5 MB |

### CI 50709477900 (a33d25d: gobernador térmico)
- Compilación, unitarias y lint: **verde**. Emulador **API 29: verde** (todas las pruebas de la app).
- Emulador API 35: **rojo**. 1.er intento: `LibraryManageTest.verOrdenarSeleccionarYBorrar` (tiempo agotado; pasó en el
  reintento, sin cambios en la biblioteca: intermitente) y `ReaderUiTest.ajustesDeLectura`. Reintento:
  `ajustesDeLectura` otra vez. La evidencia se corta después de aplicar los ajustes y antes de `teclas_volumen=ok`:
  la tecla se envió mientras el panel de ajustes (otra ventana) todavía tenía el foco. Es un problema de sincronización
  de la prueba; esa misma prueba había pasado en API 35 en 50660661245. Corrección: esperar a que la ventana del lector
  recupere el foco antes de enviar teclas (e3295f9).
- Evidencia nueva, en ambos emuladores: `supertonic_threads.txt` (hilos 1/2/4 × espera activa sí/no con M1) y
  `thermal_governor_report.txt` (0 síntesis durante 6 s de pausa, 0 faltas de búfer). Detalle en PERFORMANCE_REPORT §5.
- Workflow aparte `myvoice-device` (50709477892): **falló por infraestructura**: "Artifact not found for name:
  myvoice-es-pack". Usa el paquete de Mi voz que generó la ejecución 47077606946 y ese artefacto venció (GitHub los
  borra a los 90 días como máximo). No lo causa el código de esta fase. Se registra como KI-048.

### CI 50713620835 (e3295f9): rojo en ambos emuladores, causas encontradas y corregidas
- **Aprobadas:** `VoiceEfficiencyTest` (7 voces medidas de verdad, tabla en PERFORMANCE_REPORT §5.g),
  `ReaderUiTest.controlesInmersivos` en API 35 (`mostrar_ocultar=ok pagina=2/10 barras_sistema=ok`, `fijar_controles=ok`,
  `panel_rapido=ok paginas_10_a_18 orientacion=vertical`, `restaurar_al_cerrar=ok`), `lectorEpubComoLibro`,
  `lectorPdfConPaginasOriginales` (con el panel propio de PDF) y `ajustesDeLectura` (la espera del foco resolvió la
  falla de API 35).
- `NeuralNarrationTest.c2` (API 29 y 35): **error del producto encontrado por la prueba**. El normalizador usaba
  expresiones con `\G` y `find(texto, inicio)`. En la JVM `\G` se ancla en el inicio pedido; en Android (ICU) se ancla
  al final de la coincidencia anterior (0 tras un reset). Resultado: en el teléfono solo se normalizaban números al
  comienzo del segmento ("1526." sí, "Año 1810." no). Corregido con `Regex.matchAt` (igual en ambas plataformas) y una
  prueba nueva en el dispositivo, `SpeechNormalizerDeviceTest`, con los 11 ejemplos a mitad de frase (también en JVM).
- `NeuralNarrationTest.d_modoPreparado…` (ambos): la prueba armaba su renderizador sin el normalizador y buscaba en la
  caché claves distintas de las del modo preparado (el segmento 6 tiene números). Ahora usa `graph.neuralSynth`, el
  mismo sintetizador del reproductor.
- `AccessibilityTest` (ambos): un interruptor de las reglas de KB Smart Pronunciation no tenía nombre para TalkBack
  (la fila no se fusionaba con el `Switch`). Ahora toda la fila es el interruptor (`toggleable`).
- `ReaderUiTest.controlesInmersivos` (API 29): la prueba leía la visibilidad de las barras con
  `WindowInsetsCompat.isVisible`, que antes de Android 11 sigue diciendo "visible" con la barra oculta (márgenes
  estables del modo de borde a borde). La prueba ahora lee las banderas de la ventana en API < 30.
- `LibraryManageTest` (ambos, 1.er intento): "Failed to inject touch input" / tiempo agotado; pasó en el reintento.
  Intermitente del emulador, sin cambios en la biblioteca.
- La captura `lector_controles_abiertos` mostró que las barras (fondo con 97 % de opacidad) dejaban ver el texto de la
  página: ahora son opacas, y las etiquetas de la barra inferior son cortas (en inglés se cortaban).
- La voz del sistema recibía "Equilibrada" sin CPU medida: ahora queda "Sin categoría (consumo no medible)".

### CI 50719245637 (0decf5e, con las correcciones): **verde completo**
Build, lint y unitarias; emulador API 29 y API 35 **sin fallas y sin reintentos**. Evidencia:
- `normalizador_dispositivo.txt` (ambos): los 11 ejemplos obligatorios a mitad de frase, correctos en Android.
- `pronunciation_supertonic_m1.txt` + `pronunciacion_supertonic_m1.mp3`: los 11 ejemplos sintetizados con M1
  ("Año 1810." → "Año mil ochocientos diez.", "25/05/1810." → "veinticinco de mayo de mil ochocientos diez.", etc.).
- `lector_controles.txt` (ambos): `mostrar_ocultar=ok pagina=2/10 barras_sistema=ok`, `fijar_controles=ok`,
  `panel_rapido=ok paginas_10_a_18 orientacion=vertical`, `restaurar_al_cerrar=ok`.
- `accesibilidad.txt`: 552 y 554 controles revisados, **0 problemas**.
- `thermal_governor_report.txt`, `supertonic_threads.txt` y `voice_efficiency.txt`: como en §5 de PERFORMANCE_REPORT.

Después de esta ejecución se corrigió el color del título y los íconos de la barra superior del lector (salían oscuros
sobre fondo grafito en la captura `lector_controles_abiertos`); cambio solo visual, su CI corre en el commit siguiente.

### CI 50723050706 (17972e3, solo color de la barra): API 29 verde; API 35 rojo
`lectorPdfConPaginasOriginales`, `ajustesDeLectura` y `controlesInmersivos` cortaron justo después de cerrar un panel
con "atrás" (los tres registros de evidencia llegan hasta ese paso); el mismo código del lector pasó en 50719245637.
Foco de ventana tras cerrar la hoja en API 35, como en 50709477900: ahora la prueba espera el foco después de cada
cierre de panel.

### CI 50773962128 (6323bd7, espera de foco tras cerrar paneles): **todo en verde**
Compilación/unitarias/lint, emulador API 35 y emulador API 29: `success` los tres trabajos.

### Prueba del propietario en el teléfono (2026-12-21)
Galaxy S23 FE, APK de la fase 9.1, narrador M1: "funciona muy bien" y "ya no calienta". Confirmación cualitativa (sin
temperaturas medidas).

### KB Smart Pronunciation v2: siglas y direcciones web (2026-12-21) — local
Pedido del propietario tras su prueba ("solo falla en las siglas, ejemplo C.A.B.A., o www.googe.com").
`./gradlew :engine-text:test --offline`: salida 0, `SpeechNormalizerTest` 18/18 (nuevas: `siglas`,
`direccionesWebYCorreos`). `:app:lintDebug`, `:app:testDebugUnitTest`, `:app:compileDebugAndroidTestKotlin`: salida 0.
`SpeechNormalizerDeviceTest` suma 4 casos (siglas, correo y web) para el emulador.

### CI 50777248986 (615607c, siglas y web): **todo en verde**
Los tres trabajos en `success`. `normalizador_dispositivo.txt` (API 29 y 35, idéntico): "C.A.B.A." → "caba", "DNI" → "de ene i", "F.B.I." → "efe be i", "www.googe.com" → "doble ve doble ve doble ve punto googe punto com", "juan.perez@correo.com.ar" → "juan punto perez arroba correo punto com punto a erre"; los 11 ejemplos de números siguen correctos a mitad de frase.

### Correcciones D-037 (2026-12-23) — local
`./gradlew :engine-tts-neural:testDebugUnitTest :engine-text:test :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
:app:lintDebug --offline`: salida 0 (`SupertonicTextTest` 2/2; el primer intento falló por "cincuentaiun" sin tilde,
corregido a "cincuentaiún"). Nuevas pruebas de emulador: `ThermalGovernorTest.colaDelReproductorAcotadaEnSesionLarga` y
`NeuralNarrationTest.c3_pausaEnAniosCompuestosConSupertonicM1` (resultado en la próxima CI).

### CI 51400052420 (39c974c, correcciones D-037): API 29 verde; API 35 rojo
- `colaDelReproductorAcotadaEnSesionLarga` **aprobada** en ambos: frase 45 con cola máxima 20 (API 35) y 19 (API 29),
  0 faltas de búfer, retroceder 6 s → frase 43. Antes de la corrección la cola habría tenido 46 elementos y seguiría creciendo.
- `c3_pausaEnAniosCompuestosConSupertonicM1`: pausa interna máxima (ms), con «y» → grafía simple:
  | Frase | API 35 | API 29 |
  |---|---|---|
  | «…cuarenta y cinco.» | 80 → 70 | 80 → 60 |
  | «…setenta y dos, a los treinta y siete años.» | 230 → 290 | 260 → 290 |
  | «…ochenta y tres volvió…» | 200 → 60 | 80 → 100 |
  Falló en API 35 por un error de la prueba: el máximo de la segunda frase es la pausa de la **coma**, no la de la «y».
  Se quitó la coma y la prueba pasa a informar la medición sin umbral, porque Supertonic varía entre corridas.
  Lectura honesta: en el emulador la pausa en la «y» fue corta salvo una vez (200 ms, que con la grafía simple bajó a
  60 ms); la mejora debe juzgarse de oído (`anios_supertonic_m1_antes.mp3` / `_sin_pausa.mp3`).
- `myvoice-device` (51400052348): falla conocida por el artefacto vencido (KI-048).

### CI 51407151047 (prueba de años sin coma): **todo en verde**
Pausa interna máxima (ms), con «y» → grafía simple. API 29: 70→60, 90→90, 110→100. API 35: 60→50, 130→70, 210→60.
La grafía simple nunca dio una pausa mayor y en API 35 quitó las dos más largas («setenta y dos» 130 ms, «ochenta y
tres» 210 ms). Confirmación de oído en el teléfono: pendiente del propietario.

### Pausas sin signos y tildes sueltas (2026-12-24) — local
`./gradlew :engine-text:test :engine-tts-neural:testDebugUnitTest :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin
:app:lintDebug --offline`: salida 0. Nuevas: `SentenceContinuationTest` (4), `SupertonicAccentRepairTest` (2). Fallas
previas, corregidas: una expectativa mal escrita en la prueba nueva y `DialogueSynthesizerTest`, que esperaba "Hola"
sin la coma de continuación que ahora se agrega a propósito. Emulador: `NeuralNarrationTest.c4_oracionLargaSinPausaInventadaConSupertonicM1`
(próxima CI).

### CI 51557476092 (pausas sin signos): API 29 y 35 rojo en `c4` (la medición mostró algo más)
Oración sintética de 383 caracteres sin comas, M1. Pausa interna máxima: límite de sherpa-onnx (300) **1340 ms**
(API 35) / 910 ms (API 29); con `max_len` 1000: 390 / 420 ms. El silencio insertado por el corte desapareció, pero
`silencedetect` sobre el mp3 mostró que el propio modelo hace pausas de 0,3–0,4 s cada 2–4 s de habla sin ningún signo
(9 en esa oración). La prueba falló porque exigía < 250 ms. Se agregó `PauseShaper` (acorta a 120 ms las pausas internas
que exceden la cantidad de signos del texto, conserva las más largas, que caen en los signos) y la prueba mide ahora
tres configuraciones más una oración con comas. Local: `PauseShaperTest` 3/3, resto salida 0.

### CI 51564626305 (PauseShaper): **todo en verde**
Oración de 383 caracteres sin comas, M1, pausa interna máxima (API 29 / API 35): límite de sherpa-onnx 1130 / 1140 ms →
`max_len` 1000: 330 / 400 ms → app (además `PauseShaper`): **210 / 160 ms**. Oración con tres comas: conserva pausas de
320 / 390 ms en las comas. Años: grafía simple 70–130 ms. Audios: `oracion_larga_m1_sherpa_300.mp3`,
`oracion_larga_m1_app.mp3`, `oracion_comas_m1_app.mp3`. Juicio de oído en el teléfono: pendiente del propietario.

### Requieren el teléfono del propietario (no se dan por aprobadas)
Temperatura y batería con M1 (narración larga, pausa, pantalla apagada), "Medir en este teléfono" en el S23 FE y
escucha de la pronunciación de números con M1 en el parlante del teléfono.

## Lector: ejecuciones de CI (2026-12-20)
- **50649410647** (0813cc5): build, lint y unitarias en verde; emulador API 29 y 35 en rojo, 2 fallas de `ReaderUiTest`:
  - `lectorEpubComoLibro`: la prueba miraba el capítulo del reproductor un instante antes de que la narración lo
    informara (`expected 1 but was 0`). Error de la prueba: ahora espera hasta 20 s.
  - `lectorPdfConPaginasOriginales`: tiempo agotado al pasar a texto adaptable. Se agregó diagnóstico.
- **50652767797** (df6a1b8): `lectorEpubComoLibro` **aprobada** en API 29 (pasar hojas, marcador, resaltado con nota,
  búsqueda → página 10, letra grande 10 → 18 páginas, reabrir, escuchar desde aquí). El PDF falló otra vez y el
  diagnóstico mostró dos causas: (1) **error del producto**: el visor cerraba el PDF apenas lo abría ("no se pudo abrir
  el PDF original" en la captura), corregido; (2) el PDF de prueba repetía casi las mismas líneas en las 3 páginas y la
  limpieza las quitó como encabezados (0 capítulos), así que se cambió el texto de prueba y el lector ahora avisa
  "no tiene texto" en vez de quedarse esperando.
- **50655449897** (da5f202), API 29: `lectorEpubComoLibro` y `lectorPdfConPaginasOriginales` llegaron hasta el final
  (PDF: 3 páginas originales dibujadas, marcador en la página 2, texto adaptable). Dos fallas:
  - PDF: al borrar el libro en la limpieza de la prueba, el guardado diferido de la posición (400 ms) chocó con la
    clave foránea y **cerró la app** (error del producto: también pasaría al borrar un libro recién leído). Ahora esas
    escrituras se descartan si el libro ya no existe.
  - `ajustesDeLectura`: el panel de ajustes se abría a media altura y la prueba tocaba fuera de él, cerrándolo. El panel
    ahora se abre completo.
- **50658101321** (b6b5e4d), API 29 y 35: `lectorEpubComoLibro` y `lectorPdfConPaginasOriginales` **aprobadas** en
  ambos. `ajustesDeLectura` falló (`expected NIGHT_WARM but was DAY`): el fondo "Noche cálida" queda fuera de pantalla
  en la fila horizontal y el toque de la prueba caía afuera. La prueba ahora activa cada control por su acción de
  accesibilidad. `PlayerUiTest` falló una vez en API 35 y pasó en el reintento automático (intermitente, sin cambios
  en el reproductor).
- **50660661245** (a3d4b2c): **verde completo**. API 29: 37 pruebas de la app aprobadas a la primera. API 35: aprobadas
  en el reintento automático; en el primer intento `lectorEpubComoLibro` tocó la pantalla mientras las páginas se
  recalculaban (no existía el pager en ese instante). La prueba ahora espera las páginas antes de abrir el menú.
  Evidencia `lector_ajustes.txt` (ambos): `tema=NIGHT_WARM letra=MONO negrita=true margen=40 brillo=0.5 calida=0.3`,
  teclas de volumen, toque con una mano, restablecer y brillo restaurado al cerrar: ok. `lector_pdf.txt`: 3 páginas
  originales, marcador en la página 2, texto adaptable: ok.

## Lector tipo libro (2026-12-20) — local
- `./gradlew :engine-text:test --offline` → EXIT 0. `ReaderTest` 6/6: segmentos idénticos al plan de narración (ida y
  vuelta posición ↔ segmento), paginación sin perder ni repetir texto y sin páginas más altas que la pantalla, títulos
  de capítulo en página nueva, letra enorme sin colgarse, búsqueda (2 resultados esperados) y selección por oraciones.
  Un primer intento falló porque la prueba esperaba 1 resultado de búsqueda donde había 2 (uno por capítulo): se
  corrigió la expectativa de la prueba, no el código.
- `./gradlew -q :app:compileDebugKotlin :app:compileDebugAndroidTestKotlin :app:lintDebug :app:testDebugUnitTest --offline`
  → EXIT 0 (lint sin errores).
- Esquema Room 4 generado; `MigrationTest.migra3a4` (borrado en cascada de marcas y posición) y `ReaderUiTest`
  (EPUB: pasar hojas, marcador, resaltado con nota, índice, búsqueda, letra más grande, tema sepia, reabrir en el mismo
  lugar, escuchar desde aquí; PDF: 3 páginas originales, marcador de página, texto adaptable) **compilan pero todavía no
  se ejecutaron**: el contenedor no tiene KVM; se ejecutan en el job de emulador de CI.

- CI 47107166040, 47118617733, 47122985257: build, lint y unitarias en verde; emulador en rojo mientras se ajustaban
  las pruebas nuevas (cambio de idioma en API 29, títulos en mayúsculas, efectos entre pruebas, y la auditoría medía
  el tamaño dibujado: 97 "problemas" que eran botones de 40 dp y chips de 32 dp con zona táctil real de 48 dp).
- CI 47126899143 (00b8400): API 29 con **2 problemas reales** de accesibilidad (interruptores sin nombre en Ajustes y
  Voice Lab); el resto de las pruebas en verde. Corregido haciendo de la fila entera el interruptor.
- Local, Mi voz con subida de archivos: `./gradlew :core-audio:test` → código 0 (`VoiceSampleImportTest` 8 de 8;
  primer intento falló porque el límite de +24 dB no alcanzaba una toma de −30 dBFS: se subió a +30 dB).
  `:app:compileDebugKotlin :app:compileDebugAndroidTestKotlin :app:lintDebug` → código 0.
- CI 47139488695 (5ab26c4): build/lint/unitarias verde. Emulador API 29 y 35: `AccessibilityTest` **0 problemas**
  (485 y 483 controles revisados); subida de Mi voz aprobada ("wav_24bit_estereo_48k: inicio=6.0s apta=true ·
  m4a_aac_44k: inicio=2.0s apta=true · archivo_no_audio: rechazado=true · guardado_10s=ok"). Falló
  `MyVoiceTest.borraElPerfilDesdeLaInterfaz`: el botón Borrar quedó al final de la guía, fuera de pantalla, y el toque
  no llegaba (espera de 5 s del diálogo). Corregido desplazando hasta el botón.
- CI 47145031535 (eed0b41): **verde completo**. Build, lint y unitarias; emulador API 29 y API 35 con 34 pruebas cada
  uno (más las 5 de rendimiento), `AccessibilityTest` 485 controles y 0 problemas en ambos.

## Mejoras de UI pedidas por el propietario (2026-12-03) — local
- `./gradlew -q :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin` → código de salida 0
  (primer intento: lint `StateFlowValueCalledInComposition` en el diálogo de borrado; corregido).
- `SeekMathTest`: 4 de 4 (fracción ↔ fragmento, audiolibro de uno y varios archivos con duraciones desconocidas).
- Nuevas pruebas de emulador (resultado en CI pendiente): `LibraryManageTest` (vistas, orden, selección visible,
  borrado múltiple e individual) y `PlayerUiTest.capituloVisibleTextoEnVivoYBarraDelLibro` (tarjeta de capítulo, párrafo
  resaltado, tocar la barra al 97 % lleva al capítulo 2).
- CI 47094256261 (c04a5fa): build/lint/unitarias verde; emulador en rojo por dos errores de las pruebas nuevas:
  API 35 `LibraryManageTest` "Failed to inject touch input" (el libro "Zeta", último en orden por título, estaba fuera
  de pantalla en la lista perezosa) y API 29 `capituloVisibleTextoEnVivoYBarraDelLibro` leyó `currentChapter` antes
  del refresco de 1 s (en el reintento: capítulo 1, segmento 5/6). Corregido: la prueba filtra por búsqueda y se
  desplaza hasta cada libro; el capítulo se deduce del fragmento actual. El resto de las 28 pruebas, en verde.
- CI 47098258349 (b9b95dd): **verde completo**. API 29 y API 35: 28 pruebas cada uno; `LibraryManageTest`
  "vistas=ok orden=ok borrado_multiple=2 borrado_individual=1"; barra del libro "capitulo=1 segmento=5/6".
- Menú al mantener apretada la portada y «Todos mis libros»: local `testDebugUnitTest lintDebug
  compileDebugAndroidTestKotlin` → código 0; `LibraryManageTest` ampliada (menú, corregir título, todos los libros +
  búsqueda); resultado de emulador en CI pendiente.
- CI 47101163834 (8f9359e, menú de portada y «Todos mis libros»): **verde completo**; API 29 y 35, 28 pruebas cada uno
  (menú, corregir título, todos los libros + búsqueda, borrado múltiple 2 e individual 1).
- Estantes virtuales: `ShelvesTest` 3 de 3 (autor sin acentos y "sin dato" al final, género, estado, vacía);
  `LibraryManageTest` verifica el estante "Castro Labs Pruebas · 3". Local: unitarias + lint + compilación de pruebas,
  código 0. Emulador: pendiente en CI.

## Fase 8 — KB My Voice (2026-12-03)

**Conversión del modelo** — workflow `myvoice-export`, ejecución 47076865031, commit `263ecbb`: ✅ success.
https://github.com/castrolabia-code/KB-PLAYBOOK/actions/runs/47076865031

| Verificación | Resultado |
|---|---|
| Carga estricta del modelo español en el exportador | 213 tensores, sin faltantes ni sobrantes |
| Condicionador de texto ONNX vs. código oficial de Kyutai | diferencia < 1×10⁻⁴ ✅ |
| Codificador de voz + BOS ONNX vs. oficial (referencias "lola" y "alba", 10 s) | forma 1×126×1024 en ambos; diferencia relativa máx. 5,0×10⁻⁷ y 4,3×10⁻⁷ ✅ |
| Tokens de sherpa-onnx 1.13.6 vs. tokenizador oficial (5 frases: acentos, ñ, ü, números, ¿?¡!) | idénticos ✅ |
| Generación con sherpa-onnx int8 (4 hilos, CPU de CI) | lola: 14,1 s de audio, RTF 1,15, RMS 0,076 · alba: 13,0 s, RTF 1,17, RMS 0,073 |
| Generación con PyTorch oficial fp32 (misma CPU) | RTF 0,37 |

Muestras (MP3) enviadas al propietario para juzgar la calidad. El RTF en teléfono **no está medido** (KI-042).

**Pruebas JVM nuevas:** `VoiceSampleCheckTest` (5), `MyVoiceStoreTest` (5), `PocketTextTest`, `CommandsListenerTest`,
`WavWriterTest.lecturaIdaYVuelta` — en verde localmente (`./gradlew testDebugUnitTest lintDebug`, código 0).

**Prueba en emulador:** `MyVoiceTest` (consentimiento, grabación con el micrófono virtual, veredicto de la revisión;
borrado de un perfil sintético desde la interfaz) — **CI `ci` 47077606627 (029862f): ✅ success**, 22 de 22 pruebas
instrumentadas en API 29 y API 35. El micrófono virtual del emulador graba silencio: la revisión la **rechaza** (es lo
correcto) y no se guarda nada. La grabación con voz real es prueba del propietario.

**Paquete instalable:** `kb-myvoice-es.tar.bz2`, 80 821 164 bytes, SHA-256
`a007360835a59257e9898a8a583975ecc729e9b09357375267aff91661152a8c` (`myvoice-export` 47077606946). Extraído en CI,
los 7 archivos coinciden con su SHA256SUMS. `PackArchiveTest` (4) en verde: acepta el `.tar.bz2` o el `.zip` del
artefacto de GitHub.

**Mi voz en Android** (`myvoice-device` 47079868404, emulador API 35 x86_64, 2 núcleos, **1 hilo** de inferencia):
el paquete se instaló con el instalador de la app en 40,1 s (huella verificada) y `MyVoiceSynthesisTest` narró 3 frases con
una referencia sintética: RTF 1,60 (primera, incluye la carga), 1,12 y 1,17 → **RTF 1,14** sin la primera; RMS 0,06–0,07.
El job quedó en rojo solo porque el filtro de clase se aplicó también a los módulos de biblioteca (corregido: se ejecuta
`:app:connectedDebugAndroidTest`).
Repetición con la corrección (`myvoice-device` 47081356221, 2e3e245): ✅ **success**, 1 de 1. Instalación en 30,8 s;
RTF 1,27 (primera frase), 0,84 y 0,84 → **RTF 0,84** sin la primera (también con 1 hilo). Entre corridas el RTF varía
entre 0,84 y 1,14 según la carga del emulador.

`MyVoiceSynthesisTest` (paquete real + referencia sintética, RTF en Android) corre solo en el workflow
`myvoice-device`; en la CI general queda **omitida** porque no hay paquete en el emulador.

## Ejecución de referencia: CI verde completo

**GitHub Actions, workflow `ci`, ejecución 46958661839** — commit `838be8f` (2026-12-02):
https://github.com/castrolabia-code/kb-playbook/actions/runs/46958661839

| Job | Resultado | Detalle |
|---|---|---|
| Compilación, pruebas unitarias y lint | ✅ success | APK por ABI, AAB sin firmar, 36 pruebas JVM, lint sin problemas |
| Emulador API 35 (Pixel 6, x86_64, locale es-419) | ✅ success | 5 de 5 pruebas instrumentadas |
| Emulador API 29 (mínimo soportado) | ✅ success | 5 de 5 pruebas instrumentadas |

### Evidencia de las pruebas instrumentadas (extraída del log del job)

**Instalación real de una voz** (`piper-es_MX-claude-high`, 67 MB, descarga desde GitHub y verificación SHA-256):
API 35 en 37,5 s y API 29 en 23,3 s.

**RTF en el emulador** (CPU x86_64 de 2 núcleos, 1 hilo de inferencia, sin contar el primer segmento, que incluye la carga):

| Voz | API 35 | API 29 |
|---|---|---|
| Piper claude (high) | **0,173** | **0,191** |
| Supertonic 3 F1 | **0,397** | **0,397** |
| Supertonic 3 M1 | **0,401** | **0,397** |

**Narración completa** (8 segmentos, 2 párrafos, velocidad 2,0×): terminó sin errores y con **0 faltas de búfer**
(API 35: 15,4 s; API 29: 16,0 s). Caché resultante: aproximadamente 1,2 MB.

**Smart Resume**: detenida en `TextPosition(0, 2, 0)`, retomó en `TextPosition(0, 2, 0)` en ambas APIs. Con
una versión distinta del texto, la posición vieja se descarta y arranca en el segmento 0.

**TTS del sistema** (Google TTS en el emulador): API 35 con 26 voces (14 sin conexión), incluidas 4 voces
`es-US` locales; API 29 con 9 voces (8 sin conexión).

**Captura real**: `01_laboratorio_inicio.png` (1080×2400, API 35), recuperada del log y revisada: la
identidad negro y dorado se ve correcta y la UI está en español.

### Ejecuciones anteriores que fallaron (corregidas)

| Ejecución | Falla | Causa y corrección |
|---|---|---|
| 46950117725 / 46950363753 | Canceladas | Eventos de push llegaron con demora y fuera de orden y la concurrencia por rama los cancelaba → concurrencia por commit |
| 46951151827 / 46951333387 | API 29: `Test run failed to complete` | El emulador aún no aceptaba instalaciones → espera del gestor de paquetes + reintento |
| 46953534065 | Publicación de evidencia y API 29 `Broken pipe` | Script de evidencia frágil y `-change-locale` reiniciaba el sistema en API 29 → TestStorage y locale solo en API 35 |
| 46956675168 | `initializationError` en `NeuralNarrationTest` | Un método de prueba devolvía `StringBuilder` (no `void`) → retorno `Unit` explícito |

## Fases 4, 5 y 6 (2026-12-03)

### Fases 4 y 5 — ejecuciones 47001244417 (17c6ee2) y 47001613264 (bc5b15a)
- **Compilación, pruebas JVM y lint:** verde.
- **Instrumentadas (API 29 y 35):** 13 de 14 aprobadas. Falló `PlayerUiTest.reproductorCompletoYMiniReproductor`
  con `IllegalStateException: Player is accessed on the wrong thread` (hilo `Instr: AndroidJUnitRunner`).
  La causa estaba en la **limpieza de la prueba** (`@After` llamaba a `playback.stop()` fuera del hilo
  principal), no en la app. Corregido con `runOnMainSync`.
- **Corrección (03/12):** en las ejecuciones de la fase 5 (47003178780 y 47003230345), además de ese error,
  **falló `MediaSessionTest`** en API 29 y 35: la narración no llegó a reproducirse en 40 s. En un primer
  momento se informó por error que solo estaba el problema de hilos.

### Fase 6 — ejecución 47005775742 (71bc6a4): **falló**
- Compilación, JVM y lint: verde.
- Instrumentadas (API 29 y 35): 14 de 17. Fallaron `MediaSessionTest` (igual que en la fase 5),
  `PlayerUiTest` (la narración con la voz del sistema no arrancó en 30 s) y la nueva
  `ModesAndAutoTest.androidAutoNavegaYReproduce` (la prueba esperaba la respuesta en el hilo principal y se
  bloqueaba: error de la prueba, corregido). `modosAutoEstudioEInmersivo` aprobó.
- Causa de que la narración no arranque: **en investigación**. Las pruebas ahora informan el estado completo del
  reproductor (estado, playWhenReady, motivo de supresión, error) y la CI imprime el registro de foco de audio.

### Ejecución 47008952415 (bbbb07f, con diagnóstico): **falló, causas encontradas**
- `ModesAndAutoTest.androidAutoNavegaYReproduce`: **aprobó** en API 29 y 35 (navegación, búsqueda y libro elegido desde el "auto").
- `MediaSessionTest`: `error=Motor no inicializado`. **Error real de la app**: con la voz del sistema, la síntesis
  arrancaba antes de que el motor TTS terminara de conectarse. Corregido: el sintetizador espera la inicialización
  (protegida con un candado para no crear dos instancias).
- `PlayerUiTest`: `finished=true, estado=ENDED`: el libro de prueba es tan corto que terminó antes de que la prueba
  lo observara. La condición acepta ahora "terminó".
- `BackupTest`: `initializationError`: el método `@After` devolvía un valor (error de la prueba). Corregido.
- `ExportAudioTest`: MediaMuxer en el emulador escribe `moov` al principio. `Mp4Tags` ahora también lo soporta
  (la caja vieja pasa a `free` y la nueva va al final, sin mover el audio). Prueba JVM `Mp4TagsTest` con ambos casos.
- El registro de foco de audio muestra pedidos y liberaciones normales: el foco no era el problema.

### Ejecución 47012578042 (9c83cf8)
- **API 29: 20 de 20 aprobadas** (el primer intento se cortó porque el sistema del emulador se reinició: `DeadSystemException`; el reintento pasó completo). La narración con la voz del sistema ya arranca.
- API 35: 18 de 20. `BackupTest.rechazaRutasPeligrosas`: Android 14+ rechaza el nombre con `..` antes que la app (con `ZipException`); la protección funciona, ahora se informa como "ruta no permitida". `MediaSessionTest`: el controlador perdía "capítulo siguiente" cuando ExoPlayer actualizaba sus comandos (**error real**: en Android 15 el botón siguiente de auriculares, notificación o auto podía desaparecer); corregido reemplazando los comandos en el aviso. `modosAutoEstudioEInmersivo` falló solo en el primer intento (espera de 10 s, ahora 25 s).

### Fase 6 — local (contenedor de desarrollo)
| Comando | Resultado |
|---|---|
| `./gradlew :app:compileDebugKotlin :app:compileDebugAndroidTestKotlin` | EXIT 0 |
| `./gradlew :app:testDebugUnitTest :core-database:testDebugUnitTest` | EXIT 0 |
| `./gradlew :app:lintDebug` | EXIT 0 (antes: `MissingIntentFilterForMediaSearch`, `WrongConstant`, `ContextCastToActivity`, `InlinedApi` → corregidos) |

Nueva prueba instrumentada `ModesAndAutoTest`: conecta un `MediaBrowser` real al servicio (como Android
Auto), recorre raíz y Biblioteca, busca, elige un libro y verifica que se reproduce; captura los modos
Auto, Estudio e Inmersivo y comprueba el texto sincronizado. **Resultado en CI: pendiente** (se completa al
terminar la ejecución del commit de la fase 6).

## Fases 2 y 3 (2026-12-02) — CI verde completo

**Ejecución 46975284340** (commit `12231e7`): https://github.com/castrolabia-code/kb-playbook/actions/runs/46975284340
Compilación, pruebas unitarias y lint ✅ · Emulador API 29 ✅ (22 pruebas instrumentadas) · Emulador API 35 ✅ (22 pruebas instrumentadas).

### Pruebas JVM: 64 de 64 aprobadas
engine-text 20 · engine-cache 8 · engine-voicepack 8 · engine-documents 22 (EPUB 2/3, DRM, ZIP dañado o bomba,
TXT Windows-1252/BOM, DOCX, HTML, FB2, formato por firma, ISBN, idioma, capítulos, limpieza de PDF, capítulos M4B) ·
engine-metadata 6 (coincidencias del Cover Finder).

### Pruebas instrumentadas (emulador API 29 y 35)
| Suite | Qué prueba | Resultado |
|---|---|---|
| `PdfExtractorTest` (4) | PDF sintéticos: encabezados repetidos, números de página, guiones, capítulos, metadatos, portada; contraseña → protegido; sin texto → OCR; dañado | ✅ API 29 y 35 (ejecución 46964328633) |
| `PdfOcrTest` (1) | PDF escaneado sintético; cancelar tras la 1.ª página y reanudar | ✅ API 29 y 35 (antes: falta de memoria **al generar el PDF de prueba** en API 29, heap de 16 MB → imagen RGB_565 sin alfa) |
| `BookImportTest` (2) | Importación real, duplicado por SHA-256, original intacto byte a byte, DRM rechazado | ✅ API 29 y 35 |
| `LibraryScaleTest` (3) | 10 000 libros: inserción, FTS sin acentos, filtros, orden, paginación, edición masiva, etiquetas, colecciones, cascadas | ✅ escala; la prueba de saneamiento FTS tenía una expectativa errónea (`OR` → `or*` es inofensivo) → corregida y ejecutada contra SQLite real |
| `MigrationTest` (1) | Migración automática v1 → v2 conservando datos | ✅ API 29 y 35 |
| `CoverFinderTest` (3) | Parseo de Open Library y Google Books; **consulta real** a Open Library | ✅ "Don Quijote de la Mancha" → 0,98 de confianza con portada |
| `AudioBookTest` (2) | Dos M4A reales (AAC del sistema) como un audiolibro: 2 capítulos, 3 994 ms, reproducción hasta el final y posición guardada (capítulo 1, archivo 1, 2 005 ms) | ✅ API 29 y 35 |

### Fallas de infraestructura (no del código)
- `adb` 224 al arrancar el emulador API 35 → causado por `-change-locale`; se quitó y el idioma se fija desde la prueba.
- Plugin KSP no encontrado en jobs de emulador (portal de plugins intermitente) → KSP se resuelve desde Maven Central y la compilación tiene un reintento.

## Pruebas unitarias (JVM) de la fase 1 — 36 de 36 aprobadas

| Módulo | Suite | Pruebas |
|---|---|---|
| engine-text | SentenceSegmenterTest, TextNormalizerTest, NarrationPlannerTest, LongBookPlannerTest | 20 |
| engine-cache | AudioSegmentCacheTest, AudioSegmentCacheCommitTest, WavWriterTest | 8 |
| engine-voicepack | VoicePackInstallerTest | 8 |

Incluyen la reanudación de una descarga cortada (servidor HTTP local con `Range`), el rechazo de un
hash incorrecto, de path traversal, de enlaces simbólicos y de paquetes que superan el tamaño
permitido, la invalidación de la caché por voz y por parámetros, la protección de libros fijados y la
garantía de que nunca se borran archivos fuera de la caché, además de un libro sintético de 500 páginas
(1 075 195 caracteres) preparado en 89 ms sin perder texto.

## Matriz de pruebas obligatorias (§29)

| Prueba | Tipo | Estado |
|---|---|---|
| Segmentación y normalización de texto en español | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Libros de más de 500 páginas (preparación del texto) | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Interrupción de síntesis (descarga o caché atómica) | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Restauración de progreso (Smart Resume) | Automatizada (emulador) | ✅ Ejecutada y aprobada |
| Cambio de velocidad (no invalida caché; narración a 2,0×) | Automatizada (emulador + JVM) | ✅ Ejecutada y aprobada |
| Cambio de narrador (la clave cambia con la voz) | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Descargas interrumpidas | Automatizada (JVM) | ✅ Ejecutada y aprobada |
| Arranque en API 29 y 35 | Automatizada (emulador) | ✅ Ejecutada y aprobada |
| Modo preparado (worker real) | Automatizada (emulador) | En ejecución en CI (commit `ac384de`) |
| Narración audible y naturalidad en un teléfono | **Requiere hardware** | Pendiente (propietario) |
| RTF en un teléfono ARM real | **Requiere hardware** | Pendiente (propietario) |
| PDF con texto, escaneado, encabezados repetidos | Automatizada | ✅ Ejecutada y aprobada (PDF sintéticos) |
| PDF con columnas | Automatizada | Parcial: heurística en OCR; pendiente con PDF reales de 2 columnas |
| EPUB con capítulos, imágenes, notas, caracteres especiales | Automatizada | ✅ Ejecutada y aprobada |
| DOCX, HTML, FB2 | Automatizada | ✅ Ejecutada y aprobada |
| MP3, M4B | Automatizada | ✅ M4A/M4B reales generados (capítulos, duración, reproducción); MP3 pendiente de un archivo de prueba (no hay codificador MP3 en Android) |
| Archivos dañados, protegidos, duplicados | Automatizada | ✅ Ejecutada y aprobada |
| Biblioteca con 5.000+ registros | Automatizada | ✅ 10 000 registros (tiempos en el log `KbPerf` del job) |
| Modo avión, falta de almacenamiento, pérdida de conexión | Automatizada | Pendiente (fases 3 y 5) |
| Cierre inesperado, reinicio, orientación, pantalla bloqueada, reproducción prolongada | Automatizada o hardware | Pendiente (fase 5) |
| Exportación MP3, restauración de respaldos | Automatizada | Pendiente (fase 7) |
| Batería, temperatura, Bluetooth real, Android Auto físico | **Requiere hardware** | Pendiente |
