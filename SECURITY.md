# Seguridad — KB-PLAYBOOK

## Reportar vulnerabilidades
Abrir un *security advisory* privado en GitHub (Security → Report a vulnerability). No publicar detalles en issues abiertos.

## Estado por control

| Control | Estado | Detalle |
|---|---|---|
| Permisos mínimos | **Implementado** | La fase 0 no declara permisos. Cada permiso futuro (notificaciones, servicio en primer plano de tipo `mediaPlayback`, micrófono para KB My Voice) se justifica aquí antes de agregarlo. |
| Visibilidad de paquetes | **Implementado** | Solo se consulta la acción `TTS_SERVICE` (`<queries>`), sin `QUERY_ALL_PACKAGES`. |
| Backup automático | **Desactivado** | `allowBackup=false`, `fullBackupContent` y `dataExtractionRules` excluyen todo (D-005). |
| Claves y secretos | **Implementado** | `.gitignore` excluye `*.jks`, `*.keystore` y `keystore.properties`; la firma usará secretos de GitHub Actions. |
| Integridad del Gradle Wrapper | **Implementado** | `gradle/actions/wrapper-validation` en CI. |
| Release ofuscado | **Implementado** | `isMinifyEnabled` e `isShrinkResources` en release. |
| EPUB/ZIP: path traversal | Pendiente (fase 2) | Normalizar cada entrada y rechazar `..`, rutas absolutas y enlaces; nunca extraer fuera del directorio de trabajo. |
| ZIP bombs | Pendiente (fase 2) | Límites de tamaño descomprimido total y por entrada, de cantidad de entradas y de ratio de compresión. |
| HTML/EPUB/FB2: contenido activo | Pendiente (fase 2) | Se extrae solo texto; el HTML se interpreta sin WebView con JavaScript; los XML se parsean sin entidades externas (XXE). |
| PDF malformados | Pendiente (fase 2) | Procesamiento con límites de tiempo y memoria, en un `Worker` cancelable. |
| Modelos descargables | Pendiente (fase 1) | Solo HTTPS; SHA-256 fijado en el catálogo; verificación antes de activar un modelo; nunca se ejecuta código descargado. |
| Red | Pendiente (fase 3) | `network_security_config` con *cleartext* deshabilitado; solo hosts del Cover Finder, y solo con datos mínimos (ISBN, título, autor). |
| Grabaciones de voz | Pendiente (fase 8) | Almacenamiento interno de la app; consentimiento explícito; sin transmisión sin autorización informada. |
| Respaldos del usuario | Pendiente (fase 7) | Escritura atómica (archivo temporal y renombrado); sin sobrescribir sin confirmación; cifrado opcional con contraseña. |
| Dependencias | Parcial | Versiones fijadas en `libs.versions.toml`; se evaluará el escaneo con Dependabot o con OSV en CI. |
