# Seguridad — KB-PLAYBOOK

## Reportar vulnerabilidades
Abrir un *security advisory* privado en GitHub (Security → Report a vulnerability). No publicar detalles en issues abiertos.

## Estado por control

| Control | Estado | Detalle |
|---|---|---|
| Permisos mínimos | **Implementado** | `INTERNET` (descargar voces y, con consentimiento, portadas); `FOREGROUND_SERVICE` y `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (seguir narrando con la pantalla apagada, con notificación visible); `WAKE_LOCK` (que la CPU no se duerma mientras se reproduce). Sin micrófono, contactos, ubicación ni almacenamiento amplio. Cada permiso futuro (notificaciones, servicio en primer plano de tipo `mediaPlayback`, micrófono para KB My Voice) se justifica aquí antes de agregarlo. |
| Visibilidad de paquetes | **Implementado** | Solo se consulta la acción `TTS_SERVICE` (`<queries>`), sin `QUERY_ALL_PACKAGES`. |
| Backup automático | **Desactivado** | `allowBackup=false`, `fullBackupContent` y `dataExtractionRules` excluyen todo (D-005). |
| Claves y secretos | **Implementado** | `.gitignore` excluye `*.jks`, `*.keystore` y `keystore.properties`; la firma usará secretos de GitHub Actions. |
| Integridad del Gradle Wrapper | **Implementado** | `gradle/actions/wrapper-validation` en CI. |
| Release ofuscado | **Implementado** | `isMinifyEnabled` e `isShrinkResources` en release. |
| EPUB/ZIP: path traversal | **Implementado y probado** | `SafeZip` nunca extrae a disco: lee entradas por nombre en memoria y rechaza nombres con `..` o absolutos. |
| ZIP bombs | **Implementado y probado** | Límites de entradas (10 000), por entrada (64 MB), total (512 MB) y de relación de compresión (200:1). |
| HTML/EPUB/FB2: contenido activo | **Implementado y probado** | jsoup solo analiza: no ejecuta scripts ni carga recursos; se descartan script, style, iframe y object; su parser XML no resuelve entidades externas (XXE). |
| PDF malformados | **Implementado** | PdfBox con memoria en archivo temporal (`MemoryUsageSetting.setupTempFileOnly`), errores → "archivo dañado"; importación de hasta 512 MB; cancelable. BouncyCastle forzado a 1.86 (CVE en la 1.72). |
| Modelos descargables | **Implementado y probado** | Solo HTTPS, incluso en redirecciones; SHA-256 fijado en el catálogo y verificado antes de descomprimir; extracción con normalización de rutas, rechazo de enlaces y rutas absolutas, y límites de tamaño y de entradas; instalación atómica (staging + renombrado); nunca se ejecuta código descargado. 8 pruebas en `VoicePackInstallerTest`. |
| Red | **Implementado** | `network_security_config` sin tráfico en claro; clientes solo HTTPS, con tiempos de espera, respuestas JSON de hasta 2 MB e imágenes de hasta 8 MB; solo se envían título, autor, ISBN o idioma; el modo automático requiere consentimiento. |
| Micrófono (órdenes de voz) | **Implementado** | `RECORD_AUDIO` solo se pide al tocar el micrófono y solo se usa mientras escucha; reconocimiento en el teléfono cuando existe; en línea solo con consentimiento (D-027). |
| Grabaciones de voz | Pendiente (fase 8) | Almacenamiento interno de la app; consentimiento explícito; sin transmisión sin autorización informada. |
| Respaldos del usuario | **Implementado y probado** | Archivo nuevo elegido por el usuario (nunca se sobrescribe); cifrado opcional AES-256-GCM por bloques con PBKDF2 (210 000 iteraciones); al restaurar se validan rutas (solo `library/` y `covers/`, sin `..` ni rutas absolutas), cantidad de entradas y tamaños; los archivos se escriben a un temporal y se renombran; nunca se pisa un libro existente. `BackupCryptoTest` (7) y `BackupTest`. |
| Dependencias | Parcial | Versiones fijadas en `libs.versions.toml`; se evaluará el escaneo con Dependabot o con OSV en CI. |
| Caché de audio | **Implementado y probado** | Solo escribe dentro de su directorio; el id del libro se convierte en hash para impedir rutas maliciosas; escritura atómica; nunca borra documentos originales (`AudioSegmentCacheTest`). |
| Dependencia nativa | **Implementado** | El AAR de sherpa-onnx se verifica con SHA-256 fijo antes de compilar. |
| DRM | **Implementado y probado** | EPUB con DRM y PDF con contraseña se rechazan sin intentar eludir la protección. |
| Originales del usuario | **Implementado y probado** | Se importa una copia; quitar un libro nunca toca el original (`BookImportTest`). |
| Archivos referenciados | **Implementado** | Permisos persistentes solo de lectura; revinculación solo con SHA-256 idéntico. |
| Base de datos | **Implementado y probado** | Consultas con parámetros enlazados; búsqueda FTS con términos saneados (`consultaFtsEsSegura`); borrado en cascada. |
| Servicio multimedia exportado | **Implementado** | Necesario para la notificación, Bluetooth y el auto. Cualquier controlador puede usar Play/Pausa y ver el libro actual; **solo el sistema (controladores de confianza), Android Auto/Automotive y la propia app pueden navegar o buscar en la biblioteca** (D-023). No expone rutas de archivos: los identificadores son opacos. |
