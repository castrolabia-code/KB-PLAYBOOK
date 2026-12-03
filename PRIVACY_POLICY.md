# Política de privacidad — KB-PLAYBOOK (borrador)

> Borrador que describe el comportamiento **real** de la versión actual. Se actualiza con cada función
> nueva y se revisa antes de publicar en Google Play.

**Responsable:** Castro Labs. **Versión de la app:** 0.8.0-fase7.

## Qué datos trata la app hoy
- **Audio generado**: se guarda en una caché local de la app (borrable desde el laboratorio) y no sale del dispositivo.
- **Texto que escribís en el laboratorio de narración**: se procesa solo en tu dispositivo y se envía al motor de texto a voz que tengas configurado en Android. Si ese motor usa voces "con conexión", es el proveedor del motor quien procesa el texto según su propia política; la app indica qué voces requieren conexión.
- No se recopilan datos personales, no hay cuentas ni analítica, no hay publicidad y no se envían datos a servidores de Castro Labs (no existen).

## Permisos y conexión
- **Internet**: solo para descargar paquetes de voz cuando tocás "Descargar". Se conecta a GitHub (releases oficiales de sherpa-onnx); no se envían datos personales ni texto. Una vez instalada, la voz funciona sin conexión.
- La narración con voces neuronales se hace completamente en tu dispositivo.

## Libros importados
- Al importar, la app guarda **una copia** dentro de su almacenamiento privado; tu archivo original no se modifica ni se borra.
- El texto se procesa en el dispositivo. El reconocimiento de texto (OCR) de PDF escaneados también es local (ML Kit sin conexión): las páginas no se envían a ningún servidor.

## Android Auto
Si conectás el teléfono al auto, la pantalla del auto puede mostrar la lista de tus libros (títulos, autores,
portadas y progreso) para que elijas uno. Solo Android Auto, el sistema y la propia app pueden pedir esa
lista; otras apps instaladas no. Nada de esto sale del teléfono y del auto.

## Portadas y datos de libros (opcional)
- Si activás "Portadas y datos automáticos", o usás "Buscar portada y datos", la app consulta **Open Library**
  enviando solo título, autor o ISBN del libro; nunca su contenido. En la búsqueda manual podés incluir
  **Google Books**, que recibe los mismos datos. Las portadas de Open Library se guardan en tu dispositivo.
- Podés no activarlo y usar tus propias imágenes o la portada tipográfica generada, sin conexión.

## Modo "Mantener archivos en su lugar"
La app guarda un permiso de lectura para acceder al archivo donde está. No lo modifica, no lo mueve y no lo borra.

## Reproducción en segundo plano
Mientras escuchás, la app muestra una notificación con el título, el capítulo y la portada del libro, y
los publica para la pantalla bloqueada y los dispositivos Bluetooth o del auto que conectes. No se
envían a ningún servidor.

## Copias de seguridad
La copia automática de Android está desactivada. Los respaldos son manuales: el archivo se guarda donde vos
elijas (incluido Google Drive desde el selector de archivos, en cuyo caso lo trata Google según su política).
Contiene los datos de tu biblioteca, marcadores, notas, listas, estadísticas y ajustes y, si lo elegís, los
libros. Podés protegerlo con contraseña; sin ella, cualquiera con el archivo puede leerlo.

## Estadísticas
El tiempo de escucha se calcula y se guarda solo en tu teléfono. No hay analítica ni envío de datos.

## Órdenes de voz
El micrófono se usa solo mientras tocás el botón de voz. Si tu teléfono tiene reconocimiento sin conexión,
todo queda en el teléfono. Si no, y solo si lo permitís, el servicio de voz del sistema (por ejemplo, Google)
procesa lo que digas en ese momento según su propia política. KB-PLAYBOOK no graba ni guarda el audio.

## Exportar audio
Los archivos exportados se guardan en la carpeta que elijas. Exportá solo libros que tengas derecho a convertir.

## KB My Voice
Para crear tu voz, la app graba con el micrófono solo mientras tocás "Grabar", y solo después de que confirmes que
la voz es tuya o que tenés permiso de esa persona. La grabación (10 segundos) y su ficha (fecha del consentimiento,
fecha de creación y datos de calidad) se guardan en el almacenamiento privado de la app: no se envían a ningún
servidor, no entran en la copia automática de Android ni en los respaldos de la app. "Borrar mi voz" elimina la
grabación, la ficha y todo el audio ya generado.

## Funciones futuras (se detallarán al implementarse)
- Búsqueda de portadas: enviará solo título, autor o ISBN a catálogos abiertos (Open Library, Google Books), nunca el contenido del libro.

## Contacto
Se publicará un canal de contacto antes del lanzamiento.
