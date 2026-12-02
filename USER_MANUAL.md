# Manual de usuario — KB-PLAYBOOK (versión de diagnóstico 0.1.0-fase0)

Esta versión de prueba sirve para comprobar la narración en tu teléfono. Todavía no importa libros:
eso llega en las fases 2 y 3.

## Instalar
1. En GitHub, abrí **Actions**, elegí la ejecución más reciente de `ci` que esté en verde y descargá el artefacto **KB-PLAYBOOK-debug-apk** (viene en un .zip).
2. Pasá el `.apk` al teléfono (Android 10 o superior) e instalalo; Android va a pedir permiso para instalar apps de origen desconocido.

## Usar el diagnóstico de narración
1. **Motor de voz**: se muestran los motores TTS instalados. Tocá uno para usarlo.
2. **Voz**: se listan primero las voces en español. "Requiere conexión" indica voces que procesan el texto en línea. Si no aparece ninguna en español, instalá una en *Ajustes de Android → Sistema → Idiomas → Salida de texto a voz*.
3. **Texto de prueba**: podés editarlo. Debajo se ve cómo se divide en segmentos.
4. Ajustá **velocidad** y **tono**, y tocá **Narrar**. El segmento que se está leyendo se resalta. **Detener** corta la narración.

## Qué contarle al equipo de desarrollo
Modelo del teléfono, versión de Android, motor y voz usados, y si escuchaste cortes o pausas raras entre segmentos.
