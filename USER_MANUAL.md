# Manual de usuario — KB-PLAYBOOK (versión de prueba 0.2.0-fase1)

Esta versión de prueba sirve para escuchar las voces neuronales y comprobar la narración en tu
teléfono. Todavía no importa libros: eso llega en las fases 2 y 3.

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

## Voz del sistema
En **Voz del sistema** podés usar el motor de voz de Android (por ejemplo, el de Google) con sus voces instaladas.

## Espacio
El audio generado se guarda para no volver a generarlo. **Borrar audio generado** libera ese espacio; no toca nada más. Para borrar una voz, tocá **Eliminar** en su tarjeta.

## Qué contarle al equipo de desarrollo
Modelo del teléfono, versión de Android, voz usada, el valor de **Velocidad de síntesis** que muestra el reproductor, y si escuchaste cortes o pausas raras entre frases.
