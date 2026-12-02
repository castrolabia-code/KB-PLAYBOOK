# Manual de usuario — KB-PLAYBOOK (versión de prueba 0.3.0-fase2)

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
