# Changelog — KB-PLAYBOOK

## [Sin publicar] — fase 8 en curso

### Correcciones tras la fase 9.1 (2026-12-23, D-037)
- **Sesiones largas:** la cola del reproductor ya no crece con cada frase durante toda la sesión (conserva 2 min hacia
  atrás para retroceder). Era la causa probable de las pausas largas tras unos 35 min.
- **Años compuestos con Supertonic:** «1545» ya no se oye «mil quinientos cuarenta … cinco»: Supertonic recibe
  «cuarentaicinco» (grafía admitida por la RAE).
- **Diagnóstico en Voice Lab:** memoria del proceso, frases en cola y pausas por falta de audio.
- **Pausas donde no hay signos (Supertonic):** los fragmentos llegan enteros al modelo (antes se partían a los 300
  caracteres con 0,3 s de silencio); los cortes de oración y las oraciones partidas entre párrafos llevan coma de
  continuación, no el punto que agregaba el motor, ni pausa de párrafo.
- **Pausas que inventa la voz (Supertonic):** en oraciones largas el modelo hacía silencios de 0,3–0,4 s sin ningún
  signo; ahora se acortan, y se conservan las pausas de los signos reales. El audio de Supertonic se regenera una vez.
- **Tildes sueltas de PDF:** «accio´n», «nin˜o» se leen «acción», «niño».

### Fase 9.1 — calor, números, eficiencia de voces y controles del lector (2026-12-21, D-036) — **cerrada**
- **Cierre:** aceptada por el propietario el 2026-12-21; CI 50777248986 en verde.
- **Calentamiento (Supertonic M1):** en pausa no se genera audio; búfer con umbral alto y bajo (el motor descansa
  hasta que hace falta); descansos según el estado térmico de Android; como máximo 2 hilos en narración (1 con calor
  moderado); espera activa de ONNX Runtime desactivada; una sola síntesis neuronal a la vez (la preparación espera
  mientras se narra o si hace calor); menos escrituras de posición; temporizador y visualizador dormidos cuando no
  hacen falta. En emulador, la configuración anterior gastaba hasta 2,8 veces más CPU por el mismo audio.
  **Confirmado por el propietario en su S23 FE: "ya no calienta".**
- **KB Smart Pronunciation:** normalizador local en español de números, ordinales, decimales, millones, fechas, horas,
  romanos, monedas, porcentajes, unidades, fracciones, rangos, teléfonos, códigos y abreviaturas, con reglas
  activables y prueba en vivo en Voice Lab; el texto mostrado no cambia y el audio en caché se regenera solo donde
  la lectura cambia.
- **Eficiencia de las voces (Voice Lab):** estado térmico en vivo, diagnóstico de la narración, prueba local voluntaria
  que se detiene con calor, categorías calculadas con mediciones reales, filtros y orden, voz principal y alternativa
  de bajo consumo; el reproductor sugiere la alternativa con calor, sin cambiar de narrador por su cuenta.
- **Lector:** controles superpuestos visibles al abrir; tocar el centro los oculta y la lectura queda a pantalla
  completa sin repaginar ni mover la página; opción de fijarlos; barra superior (volver, título, capítulo, ⋮, Aa) y
  barra inferior (progreso, Índice, Marcadores, Buscar, Escuchar, Ajustes) con animaciones; alineación justificada o
  a la izquierda; panel propio para las páginas originales del PDF.
- KB Smart Pronunciation v2 (pedido del propietario tras probarlo): **siglas** («C.A.B.A.» → «Caba», «F.B.I.»/«DNI» letra
  por letra) y **direcciones web y correos** («www.googe.com» → «doble ve doble ve doble ve punto googe punto com»).
  Dos reglas nuevas que se pueden apagar en Voice Lab. Cambia la versión del normalizador: los segmentos con números,
  siglas o direcciones se vuelven a generar una vez.
- CI: `myvoice-device` falla porque venció el artefacto que usa (KI-048).

### Agregado
- **KB Smart Recap**: resumen local de lo escuchado (o del capítulo), con frases textuales del libro, sin spoilers por defecto; se puede escuchar y luego seguir. Aviso al retomar un libro tras varios días.

- **KB My Voice** (en Voice Lab, modo neuronal): consentimiento explícito, grabación de 10–20 s a 24 kHz, revisión
  de calidad (voz útil, volumen, saturación, ruido de fondo) con consejos, perfil guardado solo en el teléfono, prueba
  de escucha, "Usar mi voz" y borrado total (grabación, perfil y audio generado). Escuchar y usar quedan disponibles
  cuando se publique el modelo (D-030).
- Motor: familia Pocket TTS en `SherpaOnnxEngine` (referencia de voz, 5 pasos, temperatura 0,7) y preparación del texto
  equivalente a la de Kyutai para español (`PocketText`).
- CI `myvoice-export`: conversión reproducible del modelo español de Kyutai a ONNX int8, comparación con el código
  oficial, prueba con sherpa-onnx y paquete `.tar.bz2` determinista.

- **Diccionario de pronunciación** (Voice Lab → Pronunciación): reglas "palabra → cómo se lee" para abreviaturas, nombres
  o palabras difíciles; palabra completa, sin distinguir mayúsculas, en una sola pasada. Se aplica a todas las voces, a la
  narración, al modo preparado y a la exportación, sin cambiar el texto mostrado; al editar una regla el audio en caché se
  vuelve a generar.
- **Voz para los diálogos** (Voice Lab): los personajes hablan con otra voz del mismo paquete que el narrador
  (Supertonic: 10 estilos; Kokoro: 3 voces). Diálogos detectados solo por reglas fiables: raya al inicio del párrafo
  (con incisos del narrador) y comillas « » “ ” balanceadas. Cada segmento se une en un único archivo, así que las
  posiciones, la caché, el modo preparado y la exportación siguen funcionando igual. Desactivado por defecto.
- **Instalar el modelo de Mi voz desde un archivo** (`.tar.bz2` o el `.zip` del artefacto de CI), verificado por SHA-256.

### Fase 9 — calidad (iniciada 2026-12-03, D-034)
- Textos que estaban fijos en el código ahora se traducen (ES/EN/PT): descripciones para TalkBack (cerrar
  reproductor, barra del libro, gráfico de 14 días, visualizador, salir de la selección, valoración), "Capítulo N"
  de los capítulos sin título, nombre "Voz del sistema" y marcador del temporizador. En Android 10–12 el idioma
  elegido también vale para la notificación y Android Auto (contexto de la aplicación).
- Zonas táctiles de 48 dp: muestras de color de Ajustes (antes 28–36 dp, ahora con nombre "Color N de M" y estado
  seleccionado), estrellas de valoración (con nombre propio cada una) y el aviso "estás viendo parte de la biblioteca".
- `AccessibilityTest`: recorre Inicio, Biblioteca (las cuatro vistas, el menú Ver y Filtros), Voice Lab y Ajustes y
  falla si algún control tocable no tiene nombre para TalkBack o mide menos de 48 × 48 dp.
- **Perfiles de rendimiento** (Ajustes → Rendimiento, §25): Automático · Ahorro · Equilibrado · Alta calidad.
  Cambian de verdad los hilos de la voz neuronal (1–2 / hasta 4 / hasta 6), el audio preparado por delante
  (25 / 45 / 120 s) y, en Ahorro, reducen las animaciones. Automático elige Ahorro con menos de 3,5 GB de RAM o en
  teléfonos "low RAM", Alta calidad con 6 GB y 8 núcleos, y Equilibrado en el resto. `PerformancePlanTest` (3, JVM).
- `StartupMemoryTest`: tiempo hasta ver el logo (3 aperturas), línea "Displayed" del sistema y memoria PSS en Inicio
  y tras recorrer las secciones (valores de emulador, para detectar regresiones).
- Auditoría: la zona táctil se mide como la usa el sistema (`touchBoundsInRoot`, con la extensión a 48 dp de Compose)
  y solo en controles enteros en pantalla. Los interruptores de Ajustes y "mostrar todos los idiomas" de Voice Lab
  ahora son la fila entera (nombre para TalkBack, rol Interruptor y 48 dp).

### Agregado (pedido del propietario, 2026-12-20) — Más ajustes de lectura
- **8 fondos**: blanco, crema, sepia, verde, gris, noche, noche cálida (ámbar, menos luz azul) y negro puro (OLED).
  **Modo noche automático** con el modo oscuro del teléfono y fondo nocturno a elección.
- **Brillo propio del lector** (o el del teléfono) y **filtro de luz cálida** regulable; al cerrar el lector todo vuelve
  como estaba.
- Letra: tamaño 12–40, cinco fuentes (con serifa, sin serifa, clásica, del sistema, máquina de escribir), **letra más
  gruesa** y espacio entre letras. Página: interlineado, espacio entre párrafos, márgenes (4 opciones cada uno),
  justificado y sangría.
- Pasar páginas: **teclas de volumen** (KI-047 resuelto), tocar el borde izquierdo para volver, para avanzar (lectura
  con una mano) o que no pase páginas, y animación opcional.
- Pantalla: orientación (automática, vertical u horizontal), pantalla encendida, hora y porcentaje en el pie.
- PDF: en fondos oscuros las páginas originales se ven con los colores invertidos (desactivable).
- Panel de ajustes por secciones, con **vista previa** y **Restablecer**.
- Prueba de emulador `ReaderUiTest.ajustesDeLectura`.

### Corregido
- Visor de PDF: cerraba el archivo apenas lo abría y las páginas originales no se llegaban a dibujar (lo encontró la
  prueba de emulador).
- El espacio entre párrafos al dibujar no coincidía con el usado al paginar con la fuente clásica.
- Si un libro no tiene texto, el lector lo avisa en lugar de quedarse preparando páginas.

### Agregado (pedido del propietario, 2026-12-20) — Lector tipo libro (D-035)
- **Leer** en el menú de cada libro (mantener apretada la portada) y en su ficha. Páginas que se pasan tocando los bordes
  o deslizando, número de página y porcentaje, minutos que faltan del capítulo.
- Ajustes de lectura: tamaño de letra, tres fuentes (con serifa, sin serifa, clásica), temas día/sepia/noche,
  interlineado, márgenes, justificado y pantalla siempre encendida.
- **Marcadores** (cinta en la esquina), **resaltados** en 4 colores y **notas**: mantener apretado el texto selecciona la
  oración; se puede extender, copiar, compartir y escuchar desde ahí. Índice con capítulos y pestaña "Marcadores y notas".
- **Búsqueda** en todo el libro (sin distinguir acentos ni mayúsculas), barra de progreso para saltar.
- **Escuchar desde aquí**: la narración arranca en la página que estás leyendo; al abrir el lector, si escuchaste más
  adelante, ofrece ir a ese punto. La posición de lectura se guarda sola.
- **PDF**: páginas originales con zoom (doble toque o pellizcar), marcadores por página y modo "Texto adaptable".
- Base de datos versión 4 (marcadores, resaltados, notas y posición de lectura), incluidas en los respaldos.
- Pruebas: `ReaderTest` (6, JVM: segmentos iguales a la narración, paginación sin perder ni repetir texto, búsqueda,
  selección), `MigrationTest.migra3a4`, `ReaderUiTest` (emulador: EPUB y PDF de punta a punta).

### Agregado (pedido del propietario, 2026-12-03) — Mi voz más simple y subir una grabación
- **Guía de 4 pasos** en Mi voz: 1 permiso · 2 muestra · 3 modelo · 4 escuchar y usar. Cada paso dice qué hacer, se
  marca con ✓ al completarse y los siguientes se ven atenuados hasta entonces. Consejos plegables para teléfono y para
  micrófono de estudio.
- **Subir una grabación** (WAV, MP3, M4A/AAC, FLAC, OGG/Opus) como alternativa a grabar con el teléfono. WAV de
  8/16/24/32 bits, coma flotante 32/64 y WAVE_FORMAT_EXTENSIBLE con lector propio (`WavReader`); el resto con los
  decodificadores de Android. Se leen hasta 2 minutos, se pasa a mono, se quita la continua, se remuestrea a 24 kHz con
  sinc enventanado (Blackman, sin aliasing), se elige solo el tramo de 10 s con más voz, se ajusta el pico a −3 dBFS
  (hasta +30 dB) y se suavizan los bordes. La saturación se mide sobre el original. Misma revisión de calidad que la
  grabación; se puede **escuchar la muestra** antes de guardarla. El archivo original no se copia ni se modifica.
- `VoiceSampleImportTest` (8, JVM: mono, remuestreo 48→24 / 44,1→24 / 16→24 kHz con rechazo de 15 kHz, tramo con
  más voz, toma de estudio baja, saturación, formatos WAV, límite y rechazo). `MyVoiceTest`: subir WAV 24 bits estéreo
  48 kHz y M4A codificado en el emulador, rechazo de un archivo que no es audio, guardado de 10 s, y la guía paso a paso.

### Agregado (pedido del propietario, 2026-12-03)
- **Interfaz en portugués** (`values-pt`, 436 textos y plurales, redacción de Brasil) además de español e inglés.
- **Selector de idioma** en Ajustes: igual que el teléfono · Español · English · Português. Android 13+ usa
  `LocaleManager` (y el idioma aparece en Ajustes del sistema por `locales_config.xml`); Android 10–12 lo guarda en
  preferencias y la Activity se recrea con ese idioma. Prueba instrumentada `LanguageTest` (pt → en → es).
  Limitación: el texto de la notificación de reproducción sigue el idioma del teléfono en Android 10–12, y no hay voz
  neuronal en portugués en el catálogo (se puede narrar con la voz del sistema).

### Cambiado (pedido del propietario, 2026-12-03)
- **Logo e ícono nuevos** con el diseño aportado por el propietario (oído + libro + play en cian): ícono de la app,
  ícono monocromo, pantalla de inicio y logo "KB PLAYBOOK" en Inicio y Ajustes (D-033).
- Logo: el nombre KB-PLAYBOOK más grande (titular, extra negrita, brillo dorado) y emblema mayor.
- Biblioteca: vistas elegibles con un toque (Portadas solas / Cuadrícula / Lista), tamaño de portada (chicas, medianas,
  grandes; más grandes que antes), orden por criterio + dirección explícita (Ascendente/Descendente), botón visible
  «Seleccionar» y «Todos», botón rojo «Borrar» para uno o varios libros con confirmación que indica cuántos, y
  «Borrar» en la ficha de cada libro. El archivo original nunca se toca.
- Reproductor: barra de desplazamiento de todo el libro (arrastrar muestra capítulo y tiempo de destino; al soltar salta,
  también en audiolibros de uno o varios archivos), tarjeta destacada «Capítulo X de N» + título + «Párrafo X de Y» +
  progreso del capítulo (tocar abre la lista de capítulos), y panel «Texto» que muestra el capítulo con el párrafo que se
  está leyendo resaltado y centrado; sigue la lectura solo, tocar un párrafo salta ahí y «Volver a la lectura» retoma el
  seguimiento si se desplazó a mano.

- Biblioteca: **mantener apretada una portada** abre un menú con «Agregar a una colección» (o crear una nueva),
  «Corregir título», «Borrar» y «Seleccionar varios». Botón **«📚 Todos mis libros (N)»** que quita búsqueda, filtros y
  colección y deja el cursor en el buscador; el buscador tiene ✕ para limpiar.

- Biblioteca: vista **Estantes** (estanterías virtuales de la especificación §6): un estante por autor, género, estado o
  idioma, con las portadas en fila sobre una repisa dorada; respeta búsqueda, filtros y orden; tocar abre la ficha y
  mantener apretado abre el menú del libro. Hasta 3000 libros (aviso si hay más; la cuadrícula y la lista no tienen tope).

- Logo como el diseño del propietario: nombre en Montserrat Bold (OFL), «KB» cian y «PLAYBOOK» blanco azulado con
  brillo; en Inicio, logo centrado con el emblema arriba. Subtítulo: «Smart Book Reader».

### Corregido
- **Biblioteca: los libros no se veían en el teléfono.** Arriba se acumulaban ~12 filas de controles y a la lista le
  quedaba poco o nada de pantalla. Ahora arriba solo hay título, búsqueda y una fila de botones (Todos, Ver, Orden,
  Filtros, Seleccionar); filtros, colecciones, importar carpeta y portadas automáticas pasaron a la hoja «Filtros».
- Los controles externos (notificación, Android Auto, auriculares) no veían que la app estaba reproduciendo:
  el envoltorio de oyentes perdía métodos por la delegación de Kotlin (KI-040).
- El diálogo de borrado de Mi voz mostraba "Pausar" en lugar de "Cancelar".

### Decisiones
- D-029 (resumen extractivo) y D-030 (My Voice: modelo estándar elegido y convertido; publicación pendiente del propietario).


## [0.8.0-fase7] — 2026-12-03 (en verificación)

### Agregado
- **Estadísticas de escucha**: hoy, 7 días, total, racha, mejor racha, últimos 14 días y libros más escuchados (en Inicio).
- **Listas**: manuales (agregar desde la Biblioteca, reordenar, quitar) e **inteligentes** (guardar la búsqueda y los filtros); "Escuchar en orden".
- **Respaldos**: crear y restaurar (completo o por partes), con o sin archivos de libros y con contraseña opcional.
- **Sonidos ambientales**: lluvia, bosque, océano, viento, chimenea, río, noche, ruido blanco y rosa, con volumen propio.
- **Exportar audio** de un libro a M4A (AAC): por capítulos o en un archivo, calidad 64–192 kbps, con metadatos y portada.
- **Órdenes de voz** con el micrófono del reproductor (pausa, capítulos, retroceder/adelantar, velocidad, marcador, temporizador, "¿dónde estoy?").

### Decisiones
- D-024 (MP3 pendiente del propietario), D-025 a D-028.


## [0.7.0-fase6] — 2026-12-03

### Agregado
- **Modos de escucha** desde el chip "Modo" del reproductor:
  - **Auto**: botones enormes y alto contraste, sin animaciones, pantalla encendida opcional.
  - **Caminata**: controles por auriculares, sin visualizador y **reanudación al reconectar** los auriculares.
  - **Descanso**: temporizador a mano (15, 30, 60 min o fin del capítulo) y pantalla atenuada regulable.
  - **Estudio**: texto sincronizado con resaltado, tocar para saltar, repetir fragmento, notas y búsqueda en el libro.
  - **Inmersivo**: portada de fondo, visualizador grande y controles que se ocultan.
- **Android Auto**: biblioteca navegable en la pantalla del auto (Continuar, Biblioteca, Favoritos,
  Recientes, Colecciones), búsqueda por voz ("reproducir…") y reanudación desde el sistema.
- **Tablets**: navegación lateral y ancho de lectura cómodo.
- Ajustes "Modos de escucha".

### Corregido
- La prueba del reproductor detenía el reproductor desde un hilo incorrecto (falla de la prueba, no de la app).

### Seguridad
- Solo Android Auto, el sistema y la propia app pueden listar los libros a través del servicio multimedia.


## [0.6.0-fase5] — 2026-12-03

### Agregado
- **Narración con la pantalla apagada** mediante un servicio multimedia (Media3), con **notificación** y **controles en la pantalla bloqueada** (título, capítulo, autor y portada).
- **Auriculares, Bluetooth y controles del auto**: Play/Pausa, siguiente/anterior capítulo y saltos configurables; Play sin nada cargado retoma el último libro.
- **Interrupciones**: pausa en llamadas y avisos del GPS con reanudación automática; pausa al desconectar auriculares o Bluetooth.
- Prueba instrumentada con un controlador externo (como el de un auricular o el de la notificación).


## [0.5.0-fase4] — 2026-12-03

### Agregado
- **Diseño premium**: navegación Inicio / Biblioteca / Voice Lab / Ajustes, **mini reproductor** persistente y **reproductor completo** que se desliza desde abajo.
- **Inicio**: continuar escuchando destacado, estadísticas, recomendaciones de tu propia biblioteca, recientes, favoritos, terminados y colecciones.
- **Reproductor**: portada grande, fondo derivado de la portada con contraste garantizado, capítulo y narrador, tiempos reales (audiolibro) o estimados (≈), progreso de capítulo y libro, retroceso y avance configurables, capítulos, velocidad, **temporizador de descanso** (minutos o fin de capítulo, bajada de volumen y marcador automático), **marcadores** y adaptación vertical u horizontal.
- **Visualizadores con audio real** (espectro, onda, barras, circular, anillo, mínimo o desactivado), configurables en intensidad, sensibilidad, suavidad y color.
- **Voice Lab**: catálogo, descargas, vista previa con texto propio, voz del sistema, tono y pausas entre párrafos. **Voz por libro** desde la ficha.
- **Ajustes**: 5 temas (negro y dorado, oscuro, claro, sepia, personalizado) más "según el sistema", acento propio con contraste AA, reducir animaciones (también respeta el ajuste del sistema), saltos, visualizador, límite de caché y portadas.
- Tipografía de marca **Cormorant Garamond + Inter** (SIL OFL 1.1).

### Cambiado
- El laboratorio de diagnóstico se reemplaza por Voice Lab y el reproductor (D-021).


## [0.4.0-fase3] — 2026-12-02

### Agregado
- **Biblioteca con base de datos** (Room): búsqueda instantánea sin acentos (FTS4), filtros combinables (estado, favoritos, idioma, colección, etiqueta), orden por título, autor, fechas, progreso, duración, año, género e idioma, y paginación probada con 10 000 libros.
- Pantalla **Biblioteca**: cuadrícula o lista, 3 tamaños de portada, selección múltiple con edición masiva (favoritos, estado, género, etiquetas, colecciones, quitar), colecciones (crear, renombrar, eliminar), ficha con edición de metadatos, valoración, notas y etiquetas.
- **KB Cover Finder**: Open Library (automático con consentimiento, manual y masivo) y Google Books (manual), con niveles de confianza; imagen propia; portada tipográfica original; las ediciones manuales se respetan.
- **Importar carpetas completas**; **modo "Mantener archivos en su lugar"** con detección de archivos faltantes y revinculación segura.
- **Audiolibros MP3/M4B/M4A**: metadatos, portada incrustada, duración real, capítulos (M4B o un archivo por parte) y reproducción directa con retoma de posición.
- Navegación inferior Biblioteca / Narración; el progreso de lectura se guarda en la biblioteca.

### Decisiones
- D-016 fuentes del Cover Finder; D-017 base de datos; D-018 modos de almacenamiento.


## [0.3.0-fase2] — 2026-12-02

### Agregado
- Importación de libros **EPUB 2 y 3, PDF, TXT, DOCX, HTML y FB2** desde el selector de archivos, "Compartir" y "Abrir con".
- Capítulos: índice del EPUB (nav o NCX), títulos de DOCX y HTML, secciones de FB2 y detección de "Capítulo N", "Prólogo"… en TXT y PDF.
- Metadatos: título, autores, idioma (declarado o detectado), editorial, año, ISBN validado, sinopsis, géneros y portada (EPUB, FB2 y primera página del PDF).
- Limpieza de PDF: encabezados y pies repetidos, números de página, palabras cortadas, reconstrucción de párrafos; todos los filtros son desactivables.
- **OCR local** de PDF escaneados (ML Kit, sin conexión), con progreso, cancelación, reanudación por página y prueba de orientación.
- Rechazo de **DRM** y de PDF con contraseña, sin intentar eludirlos; mensajes claros para archivos dañados, vacíos o demasiado grandes.
- Biblioteca administrada mínima: copia por SHA-256, detección de duplicados, narración desde cualquier capítulo, modo preparado por libro; el original nunca se toca.
- 20 pruebas JVM y 5 instrumentadas nuevas (EPUB, DRM, ZIP dañado o bomba, TXT Windows-1252, DOCX, HTML, FB2, PDF sintéticos, OCR, importación).

### Seguridad
- BouncyCastle forzado a 1.86 (CVE en la 1.72 transitiva de PdfBox-Android).

### Decisiones
- D-013 OCR con ML Kit; D-014 librerías de documentos y DRM; D-015 biblioteca administrada mínima.


## [0.2.0-fase1] — 2026-12-02

### Agregado
- Motor neuronal local integrado (sherpa-onnx 1.13.6, AAR oficial verificado por SHA-256).
- Catálogo de 7 voces en español: Daniela (Argentina), Claude y Ald (México), Davefx (España) y Kokoro Dora, Alex y Santa; licencia de cada una visible en la app.
- Descarga de voces con un toque: reanudable, verificada por SHA-256 y con extracción segura.
- Caché persistente de audio por segmento, con invalidación selectiva por voz, modelo, parámetros y texto.
- Narración continua con Media3: síntesis por delante con búfer, velocidad en el reproductor (no regenera audio) y pausas entre párrafos.
- Smart Resume: guarda la posición textual (capítulo, segmento y desplazamiento) y retoma retrocediendo 3 s.
- Laboratorio de narración con métricas reales: audio preparado por delante, RTF medido y faltas de búfer.
- APK por arquitectura; AAB sin x86 de 32 bits.
- Pruebas: 36 unitarias e instrumentadas de voz real (instalación, RTF, narración completa y retoma).

### Decisiones
- D-008 licencias de voces; D-009 velocidad en el reproductor; D-010 sherpa-onnx desde GitHub; D-011 APK por arquitectura.


## [0.1.0-fase0] — 2026-12-02

### Agregado
- Proyecto Android multi-módulo (`app`, `core-model`, `core-design`, `engine-text`, `engine-tts`) con Gradle 8.14.3, AGP 8.13.2 y Kotlin 2.3.21; minSdk 29, targetSdk 36.
- `engine-text`: normalizador (NFC, guiones de corte, saltos de línea, filtros desactivables) y segmentador de oraciones para español (¿¡, rayas de diálogo, abreviaturas, iniciales, siglas, decimales, puntos suspensivos y división de oraciones largas sin perder texto). 19 pruebas unitarias.
- `engine-tts`: interfaz multimotor `TtsEngine` y adaptador `AndroidSystemTtsEngine` (voces, velocidad, tono, eventos y síntesis a archivo).
- `core-design`: paleta de marca y temas premium negro/dorado, oscuro, claro y sepia.
- Emblema vectorial original (libro abierto, Play y ondas), icono adaptativo y monocromático, y pantalla de inicio.
- Pantalla funcional de diagnóstico de narración (ES/EN).
- CI en GitHub Actions: compilación, pruebas unitarias, lint, APK debug, AAB sin firmar y pruebas instrumentadas en emulador (API 29 y 35) con captura y evidencia del TTS.
- Documentación de la §30, más `docs/MASTER_PROMPT.md`, `DECISIONS.md`, `ACCEPTANCE_CRITERIA.md` y `CLAUDE.md`.

### Decisiones
- D-001: motor neuronal integrado en la app por pedido del propietario (calidad y simplicidad); la licencia de publicación (GPL-3.0 abierta o fonemizador propio cerrado) se decide antes de publicar.
- D-002 a D-007: herramientas, modularización, posición textual, backup, tipografía y alcance de la fase 0.
