# Manual de usuario — KB-PLAYBOOK (versión de prueba 0.8.0-fase7)

Esta versión de prueba sirve para importar tus libros, escuchar las voces neuronales y comprobar la
narración en tu teléfono. La biblioteca completa y el reproductor definitivo llegan en las fases 3 y 4.

## Instalar
1. En GitHub, abrí **Actions**, elegí la ejecución más reciente de `ci` que esté en verde y descargá el artefacto **KB-PLAYBOOK-debug-apk** (viene en un .zip).
2. Dentro hay un APK por tipo de procesador. Para casi todos los teléfonos actuales usá **`app-arm64-v8a-debug.apk`**.
3. Pasalo al teléfono (Android 10 o superior) e instalalo; Android va a pedir permiso para instalar apps de origen desconocido.

## Escuchar con una voz neuronal
1. En **Voces neuronales**, tocá **Descargar** en la voz que quieras (una sola vez; después funciona sin internet). Si se corta la conexión, tocá **Reanudar descarga** y sigue desde donde quedó.
2. Cuando termina, la voz queda seleccionada. Podés cambiar de voz tocando otra que ya esté descargada.
3. Tocá el botón dorado **▶**. La frase que se está leyendo aparece resaltada abajo.
4. **‹‹ / ››** pasan a la frase anterior o siguiente. **Velocidad** cambia al instante, sin volver a generar el audio.
5. Si salís y volvés, la narración retoma donde quedó, unos segundos antes para recuperar el contexto. **Desde el principio** reinicia.

Cada voz indica su licencia: "Uso comercial permitido" o "Solo uso personal y pruebas". Para escucharla vos, cualquiera sirve.

## Navegación
Abajo están **Inicio**, **Biblioteca**, **Voice Lab** y **Ajustes**. Mientras escuchás, aparece el **mini reproductor**: tocalo para abrir el reproductor completo; el botón dorado pausa o reanuda.

## Reproductor
- **‹‹ y ››** cambian de capítulo; **↺15 y 30↻** retroceden o avanzan los segundos elegidos en Ajustes.
- **Velocidad**, **Temporizador** (minutos o al terminar el capítulo; baja el volumen al final y deja un marcador), **+ Marcador**, **Marcadores**, **Capítulos** y **Voz**.
- Con voz sintetizada los tiempos son estimados (≈); con audiolibros son reales.
- El visualizador reacciona al sonido real; cambiá su estilo en Ajustes o desactivalo.

## Con la pantalla apagada, auriculares y Bluetooth
- La narración sigue con la pantalla apagada; en la notificación y en la pantalla bloqueada tenés Play/Pausa, capítulo anterior/siguiente y los saltos.
- Los botones de auriculares y del auto funcionan igual. Si tocás Play sin haber abierto la app, retoma el último libro que estabas escuchando.
- Una llamada o un aviso del GPS pausan la narración, que sigue sola al terminar. Si desconectás los auriculares, se pausa.

## Modos de escucha
En el reproductor, tocá **Modo** y elegí:
- **Auto**: botones grandes para usar de un vistazo; la pantalla queda encendida (se puede cambiar en Ajustes). En marcha, usá los controles del volante o Android Auto.
- **Caminata**: apagá la pantalla y usá los botones de los auriculares. Si se desconectan, se pausa; al reconectarlos, sigue sola (desactivable).
- **Descanso**: elegí cuándo detenerse (15, 30, 60 minutos o fin del capítulo) y atenuá la pantalla.
- **Estudio**: ves el texto del capítulo con la frase actual resaltada. Tocá una frase para ir ahí, **Repetir fragmento** para escucharla en bucle, **Nota** para guardar un apunte (aparece en Marcadores) y buscá palabras en todo el libro.
- **Inmersivo**: portada de fondo y visualizador grande; tocá la pantalla para mostrar u ocultar los controles.
**Salir del modo** vuelve al reproductor normal.

## Android Auto
Conectá el teléfono al auto: KB-PLAYBOOK aparece entre las apps de audio. Podés elegir un libro en Continuar, Biblioteca, Favoritos, Recientes o Colecciones, o decir "reproducir *título* en KB-PLAYBOOK".

## Resumen (KB Smart Recap)
En el reproductor tocá **Resumen**: verás las frases más importantes de lo que ya escuchaste, por capítulo, tomadas textualmente del libro (no es un texto inventado). Tocá una frase para ir ahí o **Escuchar resumen y seguir**. Si volvés a un libro después de unos días, la app te lo ofrece sola.

## Sonidos ambientales
En el reproductor (y en los modos Descanso e Inmersivo) tocá **Ambiente**, elegí lluvia, bosque, océano, viento, chimenea, río, noche o ruido, y ajustá su volumen. Suena solo mientras escuchás.

## Órdenes de voz
Tocá **🎤 Voz** en el reproductor y decí, por ejemplo: «pausa», «seguir», «siguiente capítulo», «capítulo 5», «retroceder 30 segundos», «velocidad 1,5», «marcador», «temporizador 20 minutos», «dormir al terminar el capítulo» o «¿dónde estoy?». La primera vez Android pide permiso para el micrófono.

## Listas
- En **Inicio → Listas**, tocá **Nueva lista**. En la Biblioteca, mantené apretado un libro, seleccioná varios y usá **Agregar a lista**.
- **Listas inteligentes**: buscá o filtrá en la Biblioteca y tocá **Guardar como lista inteligente**; se actualiza sola.
- Abrí una lista y tocá **Escuchar en orden**: al terminar un libro sigue el siguiente.

## Estadísticas
En **Inicio**, la tarjeta **Tu escucha** muestra hoy, la semana y tu racha; tocala para ver más.

## Exportar audio
En la ficha de un libro, **Exportar…**: elegí la calidad, los capítulos y si querés un archivo por capítulo o uno solo, y después la carpeta. Se guarda en M4A (se escucha en cualquier teléfono o computadora). Se puede seguir usando la app mientras exporta.

## Respaldos
En **Ajustes → Respaldos**: **Crear respaldo** (con o sin los archivos de los libros y con contraseña opcional) y **Restaurar** (elegís qué partes). Restaurar combina con lo que ya tenés: no borra nada.

## Voice Lab
Descargá voces, escuchalas con tu propio texto y elegí la voz global. En la ficha de cada libro podés elegir una voz distinta para ese libro.

### Eficiencia de las voces
- Muestra el **estado térmico** del teléfono en vivo y, mientras narra una voz neuronal, cuántos hilos usa, cuánto audio
  tiene preparado y qué parte del tiempo está calculando.
- **Medir en este teléfono** (voluntario): genera tres frases de prueba con cada voz instalada y anota velocidad, uso de
  procesador, memoria y tamaño. Tarda unos minutos, detiene la reproducción y **se corta solo si el teléfono se calienta**.
  Sin medir, la app no muestra consumos: no inventa valores.
- Con las mediciones, cada voz recibe una categoría (**Ahorro energético**, **Equilibrada**, **Procesamiento intensivo**;
  **Alta calidad** solo si vos le diste 4 o 5 ★) y se indica si sirve para narrar al instante o conviene prepararla antes.
  Podés ordenar y filtrar por eficiencia, naturalidad (tus ★), idioma y recursos.
- Elegí una **voz principal** y una **alternativa de bajo consumo**. Si el teléfono se calienta mientras narra, el
  reproductor te **sugiere** pasar a la alternativa; nunca cambia de narrador sin que lo toques.

### KB Smart Pronunciation (números y abreviaturas)
- Antes de narrar, la app convierte a palabras lo que las voces leen mal: «1526» → *mil quinientos veintiséis*,
  «1.500.000» → *un millón quinientos mil*, «3,14» → *tres coma catorce*, «25%» → *veinticinco por ciento*,
  «Siglo XIX» → *siglo diecinueve*, «Felipe II» → *Felipe segundo*, «25/05/1810» → *veinticinco de mayo de mil
  ochocientos diez*, «120 km/h» → *ciento veinte kilómetros por hora*, «5 mg» → *cinco miligramos*, «Dr. Pérez» →
  *doctor Pérez*; también horas, monedas, fracciones, rangos, teléfonos y códigos.
- **Siglas:** «C.A.B.A.» → *Caba*; las que no se pueden pronunciar van letra por letra: «F.B.I.» → *efe be i*,
  «DNI» → *de ene i*. Las que ya se leen como palabra («UBA», «NASA») quedan igual.
- **Direcciones web y correos:** «www.googe.com» → *doble ve doble ve doble ve punto googe punto com*;
  «juan.perez@correo.com.ar» → *juan punto perez arroba correo punto com punto a erre*. El «https://» no se lee.
- Funciona sin conexión y con todas las voces. El texto que leés no cambia: solo cambia lo que se pronuncia.
- En Voice Lab podés probar cualquier frase y escucharla, activar o desactivar cada regla, elegir si la coma es
  decimal, cómo leer «$» y si el día 1 se lee «primero de mayo» o «uno de mayo». Cuando el caso es ambiguo, la app no inventa: lee los
  números tal cual. Tu diccionario de pronunciación se aplica primero.

### Calor y batería
- En pausa la app **no genera audio**. Mientras narra, prepara unos segundos por delante y descansa; si el teléfono se
  calienta, usa menos hilos y descansa más, sin cambiar la voz ni bajar su calidad.
- Para libros largos con voces exigentes, **Preparar todo el audio** (ficha del libro, sección «Escuchar sin esperas») genera el audio antes y después se
  escucha sin calcular nada. La preparación se pausa sola mientras escuchás o si el teléfono está caliente.

## Biblioteca
- La app abre en **Biblioteca**. Arriba: **Importar libro**, **Importar carpeta** (todos los libros de una carpeta; los audios de una misma carpeta se agrupan como un audiolibro) y el modo de guardado: **Guardar copia en la app** (por defecto) o **Mantener archivos en su lugar** (no ocupa espacio extra).
- Buscá por título, autor, género o ISBN; filtrá por Escuchando, Pendientes, Terminados, Favoritos o idioma; ordená y cambiá entre cuadrícula y lista.
- Mantené apretado un libro para **seleccionar varios** y aplicar acciones (favoritos, estado, colección, etiqueta, género, quitar).
- Tocá un libro para ver su **ficha**: editar datos, valorarlo, etiquetarlo, cambiar la portada y **Escuchar** o **Continuar**.
- **Portadas**: la primera vez la app pregunta si querés buscarlas automáticamente en Open Library (solo envía título, autor o ISBN). También podés usar **Buscar portadas** para toda la biblioteca, elegir una **imagen propia** o crear una **portada tipográfica**.
- **Audiolibros MP3/M4B**: se escuchan tal cual, con sus capítulos, sin voz sintetizada.

## Leer (lector tipo libro)
- Mantené apretada la portada y elegí **Leer**, o tocá **📖 Leer** en la ficha del libro. Funciona con EPUB, PDF, TXT,
  DOCX, HTML y FB2 (los audiolibros MP3/M4B no tienen texto).
- **Pasar la hoja:** tocá el borde derecho (o deslizá hacia la izquierda); el borde izquierdo vuelve atrás.
- **Controles:** al abrir el libro se ven arriba y abajo. Tocá el centro de la página para ocultarlos (la lectura queda
  a pantalla completa, sin barras del sistema) y otra vez para mostrarlos. Mostrar u ocultar no cambia la página.
  - *Arriba:* **‹** volver, título y capítulo actual, **⋮** más opciones (marcador de la página, páginas originales del
    PDF, **Fijar controles**) y **Aa** ajustes.
  - *Abajo:* barra de progreso (porcentaje y minutos que faltan del capítulo) y **Índice**, **Marcadores**, **Buscar**,
    **▶ Escuchar** desde esta página y **Ajustes**.
  - **Fijar controles** los deja siempre a la vista. En Ajustes → *Controles* también podés desactivar la pantalla
    completa al ocultarlos.
- **Ajustes (Aa):** vista previa arriba y secciones:
  - *Letra:* tamaño, fuente (con serifa, sin serifa, clásica, sistema, máquina de escribir), letra más gruesa, espacio entre letras.
  - *Página:* interlineado, espacio entre párrafos, márgenes, alineación (justificada o a la izquierda), sangría.
  - *Colores y luz:* 8 fondos (blanco, crema, sepia, verde, gris, noche, noche cálida, negro); modo noche automático
    con el modo oscuro del teléfono; brillo propio del lector; luz cálida; en PDF, invertir colores en fondos oscuros.
  - *Pasar páginas:* qué hace el borde izquierdo (volver, avanzar con una mano o nada), teclas de volumen, animación.
  - *Pantalla:* orientación, pantalla encendida, hora y porcentaje abajo.
  - *Controles:* siempre visibles, pantalla completa al ocultarlos.
  - **Restablecer** vuelve todo a como venía. Los cambios se ven en vivo mientras el panel está abierto.
  - En las **páginas originales de un PDF** el panel muestra solo lo que las afecta (colores y luz, invertir colores,
    pasar páginas, pantalla y controles); la letra y los márgenes se ajustan en **Texto adaptable**.
- **Resaltar y anotar:** mantené apretada una oración; elegí un color, **Nota**, **Extender**, copiar, compartir o
  escuchar desde ahí. Tocá un resaltado para cambiarle el color, editar la nota o borrarlo. Todo aparece en
  Índice → **Marcadores y notas**.
- El libro se abre donde lo dejaste. Si mientras tanto lo escuchaste más adelante, el lector te ofrece ir a ese punto.
- **PDF:** se ven las páginas originales; doble toque o pellizcar para ampliar. **Texto adaptable** muestra el mismo PDF
  como texto con tu letra y tus colores. El paso entre ambos modos es aproximado.
- Limitaciones: en EPUB no se ven imágenes ni cursivas; la selección es por oraciones; todavía no hay lectura en
  desplazamiento continuo (solo por páginas).

## Importar y escuchar un libro
1. En **Libros**, tocá **Importar libro** y elegí uno o varios archivos EPUB, PDF, TXT, DOCX, HTML o FB2 (del teléfono, la tarjeta SD, Google Drive, etc.). También podés usar **Compartir** o **Abrir con** desde otra app.
2. La app guarda una copia: **tu archivo original no se modifica**. Si importás el mismo archivo dos veces, se reconoce como duplicado.
3. Tocá el libro para ver sus capítulos. **Escuchar** retoma donde quedaste; tocar un capítulo empieza desde ahí.
4. **Preparar todo** genera el audio del libro de antemano, para escuchar después sin esperas (puede tardar en libros largos).
5. Si un PDF es escaneado (fotos de páginas), la app ofrece **Reconocer texto (OCR)**. Es local y sin conexión; si lo interrumpís, sigue desde la última página procesada.
6. Los libros con protección (DRM) o PDF con contraseña no se pueden importar: KB-PLAYBOOK no elude protecciones.
7. **Quitar de la app** borra la copia y su audio, nunca tu archivo original.

## Voz del sistema
En **Voz del sistema** podés usar el motor de voz de Android (por ejemplo, el de Google) con sus voces instaladas.

## Espacio
El audio generado se guarda para no volver a generarlo. **Borrar audio generado** libera ese espacio; no toca nada más. Para borrar una voz, tocá **Eliminar** en su tarjeta.

## Qué contarle al equipo de desarrollo
Modelo del teléfono, versión de Android, voz usada, el valor de **Velocidad de síntesis** que muestra el reproductor, y si escuchaste cortes o pausas raras entre frases.
