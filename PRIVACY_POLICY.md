# Política de privacidad — KB-PLAYBOOK (borrador)

> Borrador que describe el comportamiento **real** de la versión actual. Se actualiza con cada función
> nueva y se revisa antes de publicar en Google Play.

**Responsable:** Castro Labs. **Versión de la app:** 0.2.0-fase1.

## Qué datos trata la app hoy
- **Audio generado**: se guarda en una caché local de la app (borrable desde el laboratorio) y no sale del dispositivo.
- **Texto que escribís en el laboratorio de narración**: se procesa solo en tu dispositivo y se envía al motor de texto a voz que tengas configurado en Android. Si ese motor usa voces "con conexión", es el proveedor del motor quien procesa el texto según su propia política; la app indica qué voces requieren conexión.
- No se recopilan datos personales, no hay cuentas ni analítica, no hay publicidad y no se envían datos a servidores de Castro Labs (no existen).

## Permisos y conexión
- **Internet**: solo para descargar paquetes de voz cuando tocás "Descargar". Se conecta a GitHub (releases oficiales de sherpa-onnx); no se envían datos personales ni texto. Una vez instalada, la voz funciona sin conexión.
- La narración con voces neuronales se hace completamente en tu dispositivo.

## Copias de seguridad
La copia automática de Android está desactivada. Los respaldos futuros serán manuales y guardados donde vos elijas.

## Funciones futuras (se detallarán al implementarse)
- Búsqueda de portadas: enviará solo título, autor o ISBN a catálogos abiertos (Open Library, Google Books), nunca el contenido del libro.
- KB My Voice: las grabaciones quedan en tu dispositivo salvo autorización explícita.

## Contacto
Se publicará un canal de contacto antes del lanzamiento.
