# MASTER PROMPT — KB-PLAYBOOK · Smart Audiobook Player · by Castro Labs

> Especificación entregada por el propietario el 2026-12-02. Es la fuente de requisitos del producto.
> Se conserva aquí para que cualquier sesión nueva pueda retomar el trabajo. Las listas se compactaron
> en línea sin quitar ni agregar requisitos. Las decisiones que interpretan o ajustan este texto se
> registran en `DECISIONS.md`.

## 1. Rol profesional
Equipo multidisciplinario de máximo nivel: arquitectura Android; Kotlin y Jetpack Compose; IA y síntesis neuronal de voz; ingeniería y procesamiento de audio digital; procesamiento de PDF y EPUB; OCR; diseño gráfico e identidad corporativa; UI/UX multimedia; optimización de rendimiento y energía; seguridad y privacidad; automatización, GitHub Actions y CI/CD; control de calidad y publicación en Google Play.

Misión: diseñar, desarrollar, probar, documentar y preparar para distribución comercial **KB-PLAYBOOK — Smart Audiobook Player, by Castro Labs**. No un prototipo superficial, demo visual ni funciones simuladas: producto funcional, estable, atractivo, escalable y comercialmente distribuible. Tomar decisiones técnicas autónomas razonables sin pedir confirmación para decisiones menores; documentar decisiones, problemas y soluciones.

## 2. Concepto general
Plataforma personal de audiolibros: importar libros digitales, convertirlos en narraciones con voces neuronales y reproducirlos con experiencia de reproductor musical premium. Cargar PDF o EPUB, elegir narrador y empezar a escuchar sin convertir antes todo el documento.
Orientada a: conducción, caminatas, viajes, actividades domésticas, estudio, lectura recreativa, descanso antes de dormir, personas que prefieren escuchar, personas con dificultades de lectura visual.
Inspiración funcional en Spotify, Poweramp, Audible y Smart AudioBook Player **sin copiar** diseños, marcas, recursos ni elementos protegidos. Identidad visual propia.

## 3. Requisitos generales
Nombre KB-PLAYBOOK; subtítulo Smart Audiobook Player; marca Castro Labs; Android; mínimo Android 10 (API 29); celulares y tablets; vertical y horizontal; arquitecturas según disponibilidad de dependencias; interfaz multilingüe ampliable; español latinoamericano prioritario; principal offline; online opcional; sin registro; sin servidores propios obligatorios; sin suscripciones; sin publicidad en la propuesta inicial; sin límites artificiales de libros ni horas; biblioteca optimizada para más de 5.000 libros; distribución APK y AAB; desarrollo en GitHub; compilación y pruebas con GitHub Actions.
Dependencias gratuitas y preferentemente de código abierto con licencias que permitan el uso y la distribución comercial. Verificar la licencia individual de cada motor, modelo, fuente, imagen, sonido y dependencia. No asumir que un modelo descargable gratis permite uso comercial.

## 4. Identidad visual premium
La estética es requisito fundamental. Identidad sofisticada, elegante, moderna y profesional.
Paleta: negro profundo #090909; grafito #181818; dorado #C9A45C; champán #E9D4A1; blanco marfil #F5F3EF; gris secundario #808080. Dorado como acento, sin ornamentación excesiva.
Logo: emblema original con libro abierto, ondas sonoras, botón triangular Play, identidad negra y dorada, geometría elegante y reconocible. Crear logo principal, icono adaptativo, icono monocromático, variante horizontal, variante compacta, pantalla de inicio y recursos escalables (preferir vectoriales originales).
Sistema de diseño: Material 3 personalizado; Compose; tarjetas con esquinas suavemente redondeadas; sombras sutiles; degradados moderados; transparencias controladas; tipografía moderna y legible; iconografía coherente; jerarquías claras; animaciones fluidas; transiciones moderadas; estados de carga elegantes; diseño adaptable; contraste adecuado; controles accesibles; opción de reducir o desactivar animaciones. Evitar aspecto genérico o solo controles predeterminados.
Temas: 1) negro y dorado premium, 2) claro, 3) oscuro, 4) sepia, 5) personalizado. Fondos dinámicos derivados de portadas garantizando contraste y legibilidad.

## 5. Estructura principal
Cinco secciones: **HOME** (continuar escuchando, últimos agregados, comenzados, favoritos, colecciones, terminados, listas, acceso rápido al reproductor, estadísticas resumidas, recomendaciones basadas solo en la biblioteca personal); **LIBRARY** (cuadrícula, lista, estanterías virtuales, tamaños de portada, búsqueda instantánea, filtros, orden, selección múltiple, edición masiva, colecciones); **PLAYER**; **VOICE LAB**; **SETTINGS** (general, almacenamiento, respaldos, accesibilidad, apariencia, motores, diagnóstico). Mini reproductor permanente mientras haya sesión activa.

## 6. Biblioteca inteligente
Escalable y rápida; sin máximo artificial; optimizada para 100, 1.000 y más de 5.000 elementos.
Formatos: PDF, EPUB, TXT, DOCX, HTML, FB2, MP3, M4B. Documentos se procesan para narración; audiolibros existentes se reproducen directo sin resintetizar. Otros formatos solo con implementación estable y legalmente distribuible. **No eludir DRM.**
Importación: archivo individual, selección múltiple, carpetas completas, almacenamiento interno, tarjetas SD, selector de documentos, Google Drive y otros proveedores SAF, función Compartir, detección de duplicados, importación masiva en segundo plano. Elegir entre copiar a biblioteca administrada o conservar referencias persistentes. Validar disponibilidad y ofrecer recuperación si se movieron o borraron. **Nunca eliminar un original sin autorización explícita.**
Metadatos por libro: título, subtítulo, autor, editorial, año, ISBN, género, idioma, sinopsis, portada, páginas, capítulos, duración estimada, duración real, progreso, narrador, fecha de incorporación, última reproducción, estado, etiquetas, valoración, notas, marcadores.
Orden y filtros: autor, título, género, año, incorporación, última reproducción, progreso, duración, idioma, favoritos, pendientes, escuchando, terminados. Indexación, paginación y carga diferida de imágenes.

## 7. KB Cover Finder
Modos: automático al importar, manual, masivo. Fuentes legítimas: Open Library, Google Books, otros catálogos abiertos; sin infraestructura propia ni pagos; respetar términos, almacenamiento, atribuciones, cuotas y derechos de imágenes.
Identificación por ISBN, título, autor, editorial, idioma, año, metadatos internos y nombre de archivo, con niveles de confianza: alta confianza → asignación automática según configuración; ambigüedad → alternativas para elegir.
Funciones: extraer portada de EPUB; identificar portadas en PDF; buscar alternativas; ver ediciones; elegir manualmente; cargar imagen propia; recortar y ajustar; generar portadas tipográficas originales; corregir y completar metadatos; descarga en lote; reintentar fallidas; conservar ediciones manuales; progreso masivo. Portadas visibles offline cuando su almacenamiento esté permitido. **No enviar documentos completos** a servicios bibliográficos: solo los datos necesarios.

## 8. Reproductor profesional
Pantalla: portada grande, título, autor, capítulo, narrador, tiempo transcurrido, tiempo restante estimado o real (identificado), progreso de capítulo y de libro, barra de navegación, Play/Pausa destacado, capítulo anterior/siguiente, retroceso y avance configurables, favoritos, marcadores, capítulos, velocidad, temporizador, acceso a configuración de voz, cola, menú contextual.
Funciones: reproducción continua, pausa/reanudación, navegación por capítulos y párrafos, repetición de fragmentos, retroceso 5–60 s, avance 5–120 s, velocidad, volumen, tono si el motor lo permite, conservación de tono al cambiar velocidad cuando sea viable, marcadores rápidos, historial de navegación, mini reproductor, controles en notificación y pantalla bloqueada, widget, botones multimedia, auriculares Bluetooth, sistemas de audio del automóvil.
**Smart Resume**: guardar automáticamente la posición exacta; recuperarla tras cerrar la app, reiniciar, llamadas, interrupciones de audio, cambio de libro o narrador y desconexiones. Opción de retroceder unos segundos al reanudar. Posición por **capítulo, segmento y desplazamiento textual** además de tiempo cuando corresponda; no depender solo de segundos para documentos sintetizados.

## 9. Visualizadores de audio
Forma de onda horizontal, espectro, barras verticales, ondas circulares, anillo pulsante, minimalista, desactivado. Reaccionar al audio real cuando las APIs lo permitan; **no presentar animaciones aleatorias como análisis real**. Usar PCM o captura autorizada. Configurar estilo, intensidad, color, sensibilidad y velocidad. Suspender con pantalla apagada o sin reproducción; priorizar batería.

## 10. KB Voice Lab
El motor de narración es el componente más importante. Arquitectura multimotor con interfaces abstractas para agregar, actualizar o reemplazar motores sin reconstruir la app.
Prioridad: 1) neuronales locales, 2) TTS nativo de Android, 3) online opcionales desactivados por defecto. Lo básico no requiere Internet.
Candidatas a investigar y comparar: Sherpa-ONNX, Piper, Kokoro, VITS, ONNX Runtime, motores Android, otros. No incorporarlos todos: elegir el mejor equilibrio entre naturalidad, licencia comercial, rendimiento, estabilidad, tamaño y memoria.
Catálogo inicial: 10–20 voces reales según disponibilidad y licencias. Prioridad: español latinoamericano, español argentino si hay modelos adecuados, español de España, inglés, portugués, italiano, francés, alemán, otros. Voces masculinas y femeninas. **No inventar voces, acentos ni estilos** que el modelo no produzca.
Gestor de voces: catálogo, vista previa, descarga, instalación, actualización, eliminación, verificación de integridad, tamaño, idiomas, licencia, requisitos de memoria, estado, reanudación de descargas. APK base pequeño; modelos como paquetes separados; importar paquetes ya descargados.
Narración configurable: velocidad, tono, volumen, pausas entre frases, párrafos y capítulos, entonación si el modelo lo permite, diccionario de pronunciación, perfiles, voz global, voz por libro, previsualización. **Habilitar solo parámetros realmente compatibles** con cada motor.
Narrador y personajes: voces distintas para narrador, personajes, diálogos y fragmentos; asignación por etiquetas o selección de texto; reglas por signos de diálogo cuando sean fiables; conservar narración de voz única.

## 11. KB My Voice — clonación de voz
Módulo independiente para usar la voz propia. Investigar clonación local o generación autorizada de modelos personales. Cuando la viabilidad esté demostrada: grabación de muestras, indicaciones, detección de ruido, control de calidad, preparación, perfil personal, previsualización, eliminación, uso como narrador. Consentimiento explícito; no transmitir grabaciones sin autorización informada; proteger archivos y perfiles; **no clonar terceros sin autorización**; no afirmar calidad profesional sin pruebas reales. Si no es viable en Android 10 o equipos modestos, mantenerlo experimental y documentar requisitos o alternativas. No comprometer el funcionamiento principal.

## 12. Smart Text Engine
EPUB: estructura interna, texto, capítulos, índices, orden de lectura, metadatos, portadas, imágenes y notas, posiciones textuales estables.
PDF: extracción, reconstrucción de párrafos, eliminación configurable de encabezados y pies repetidos, omisión de números de página, unión de palabras cortadas, detección de columnas, orden de lectura, capítulos, índices, notas al pie, abreviaturas, números romanos, normalización Unicode, puntuación, caracteres especiales, detección de idioma.
OCR: detectar PDF escaneados o sin texto; OCR local cuando sea posible (evaluar ML Kit, Tesseract y otras); por páginas, progresivo, orientación, cancelación, reanudación, avance, errores, multilingüe según modelos. Informar cuando la calidad impida un reconocimiento confiable.
Integridad: **original intacto**; transformaciones solo sobre una representación interna; **no resumir, reescribir, censurar, completar ni inventar** durante la lectura normal; filtros automáticos desactivables.

## 13. Smart Audio Cache
Modo inmediato (narrar mientras se genera) y modo preparado (capítulo, varios, libro completo, lista de libros).
Búfer: segmentación inteligente, generación anticipada, cola de síntesis, búfer adaptable, caché persistente, prioridades, recuperación ante interrupciones, continuidad entre segmentos, preparación del capítulo siguiente; minimizar silencios accidentales.
Almacenamiento: límite de caché, borrar audio generado, conservar libros, liberar espacio automáticamente, ver espacio ocupado, preparar solo con Wi-Fi o solo cargando si se pide. Clave de caché: libro, versión del texto, voz, versión del modelo y configuración de síntesis; invalidar solo segmentos afectados; **nunca borrar originales al limpiar la caché**.

## 14. Modos de escucha
Normal (completo). **KB DRIVE**: interfaz simple, botones grandes, máximo contraste, Play/Pausa, avance/retroceso, capítulo, tiempo restante, portada, narración continua, control multimedia, Bluetooth, Android Auto; sin animaciones distractoras ni edición compleja. **Caminata**: pantalla apagada, controles de auriculares, bajo consumo, pausa al desconectar auriculares, reanudación configurable, controles accesibles. **Descanso**: temporizador, fin al terminar capítulo, bajada gradual de volumen opcional, voz personalizada, pantalla tenue, sonidos ambientales opcionales, marcador automático. **Estudio**: texto sincronizado, resaltado de párrafos o frases según precisión, marcadores, notas, repetición, velocidad, búsqueda, navegación precisa, resúmenes. **Inmersivo**: portada destacada, fondos dinámicos, visualizadores, narradores personalizados, sonidos ambientales, sin distracciones.

## 15. Android Auto y Bluetooth
AndroidX Media3 (evaluar MediaLibraryService, MediaSession, ExoPlayer): biblioteca navegable, segundo plano, controles multimedia, Bluetooth, controles del auto, recuperación de sesiones, notificación multimedia, audio focus, pausas e interrupciones, llamadas, indicaciones del GPS, cambios de salida. Android Auto según requisitos vigentes para apps multimedia; sin interfaces incompatibles con la seguridad del automóvil; distinguir modo auto del teléfono vs. interfaz administrada por Android Auto. Pruebas automatizadas cuando sea posible y documentar pruebas físicas pendientes.

## 16. KB Audio Creator
Exportar a MP3: fragmento, capítulo, varios capítulos, libro. Calidad 64/96/128/192/320 kbps si el codificador lo permite; mono/estéreo; narrador; velocidad; pausas; nombre; carpeta; un archivo por capítulo o uno completo. Metadatos: título, autor, género, capítulo, pista, portada, narrador. Cola, progreso, pausa, cancelación, reanudación si es viable, estimación de espacio, aviso de almacenamiento insuficiente, segundo plano, recuperación. Codificador MP3 estable con licencia que permita distribución comercial; evitar dependencias pesadas. Exportar solo contenido que el usuario esté autorizado a convertir.

## 17. Sonidos ambientales
Lluvia, bosque, océano, viento suave, chimenea, río, ambiente nocturno, ruido blanco, ruido rosa. Grabaciones propias, generación procedural o licencias adecuadas. Volumen independiente; bucle sin cortes cuando sea posible; desactivados por defecto. Sin ecualizadores, compresores ni masterización compleja en la primera versión; priorizar volumen, velocidad y claridad.

## 18. Listas de reproducción
Manuales: crear, renombrar, editar, eliminar, reordenar arrastrando, agregar libros y capítulos, reproducir en orden, elegir siguiente, agregar a la cola. Inteligentes: por autor, género, duración, idioma, favoritos, pendientes, comenzados, terminados, fecha de incorporación, etiquetas, valoraciones; filtros combinables.

## 19. KB Smart Recap
Resumen del capítulo, del libro y de **lo escuchado hasta el momento** (clave para retomar). Sin spoilers por defecto. Modular: extractivo local básico; evaluar generativos locales; online opcionales y voluntarios; sin APIs comerciales obligatorias; procesamiento progresivo; referencias a capítulos y fragmentos. No confundir sinopsis bibliográfica con resumen del contenido. No inventar eventos, personajes ni conclusiones. Identificar textos generados con IA. Modelos avanzados opcionales.

## 20. Comandos de voz
Reproducir, pausar, continuar, retroceder, avanzar, capítulo siguiente/anterior, detener. Priorizar controles multimedia y asistentes compatibles. Micrófono no activo permanentemente por defecto; permisos solo cuando hagan falta; documentar qué funciona offline y qué depende del sistema o servicios externos.

## 21. Respaldos y portabilidad
Copias locales; exportar configuración, metadatos, listas, marcadores y progreso; restauración completa y selectiva; Google Drive opcional. Elegir solo datos o datos más archivos de libros. SAF cuando alcance; integración específica con Drive solo si se justifica. Sin sincronización obligatoria. Proteger respaldos con datos personales y evitar sobrescrituras accidentales.

## 22. Estadísticas
Panel elegante: horas totales, por semana, por mes, terminados, pendientes, en progreso, autores y géneros preferidos, duración media de sesión, objetivos personales, historial. Locales por defecto; sin rastreadores publicitarios ni datos innecesarios.

## 23. Modelo comercial
Arquitectura para FREE y PRO. FREE: biblioteca sin límite, PDF y EPUB, reproducción offline, motor básico, portadas automáticas, Bluetooth, Android Auto, reproductor completo, marcadores, gestión básica. PRO (pago único): voces avanzadas, configuración avanzada de narradores, clonación personal cuando sea viable, exportación MP3, resúmenes avanzados, estética ampliada, organización avanzada. Variante de desarrollo con todo habilitado para pruebas. Sistema desacoplado de permisos y funciones comerciales. **Sin licencias falsas ni compras simuladas en producción.** Facturación vigente de Google Play cuando corresponda. No ofrecer servicios online de costo variable ilimitado por un pago único.

## 24. Arquitectura técnica
Android nativo. Candidatas (no obligatorias): Kotlin, Compose, Material 3, Media3, Room/SQLite, Coroutines, Flow, DataStore, WorkManager, Readium Kotlin, PDFBox Android u otras verificadas, ML Kit o Tesseract, Sherpa-ONNX, ONNX Runtime, Coil, SAF, Gradle, GitHub Actions. Verificar compatibilidad, documentación, mantenimiento, seguridad y licencia. Versiones estables compatibles; **no inventar versiones, APIs ni dependencias**.
Módulos propuestos (adaptar para evitar modularización innecesaria): app, core-ui, core-design, core-database, core-storage, core-security, core-audio, core-models, core-network, feature-home, feature-library, feature-import, feature-reader, feature-player, feature-voices, feature-cover-finder, feature-ocr, feature-audio-export, feature-playlists, feature-recap, feature-car, feature-backup, feature-settings, engine-text, engine-tts, engine-cache, engine-voice-cloning, engine-summarization.
Separar interfaz, casos de uso, dominio, persistencia, documentos, síntesis, reproducción y servicios externos. Sin dependencias circulares ni acoplamiento excesivo.

## 25. Rendimiento
Carga diferida, procesamiento por segmentos, paginación, caché, descarga selectiva de modelos, gestión de memoria, asincronía, cancelación, poco trabajo en segundo plano, imágenes optimizadas, almacenamiento insuficiente, liberación de recursos, adaptación automática al dispositivo. Evaluar 3 GB, 4 GB y 6 GB+ de RAM, procesadores modestos, Android 10+. Perfiles: ahorro, equilibrado, alta calidad (adaptan modelos, búfer, animaciones y concurrencia). Medir apertura, fluidez, tiempo hasta narrar, memoria, velocidad de síntesis, batería, temperatura, tamaño de APK, caché. Objetivo: motores locales para narración inmediata **más rápidos que tiempo real** en dispositivos compatibles; si no, preparación previa o motor alternativo. **No inventar resultados de rendimiento.**

## 26. Seguridad y privacidad
Permisos mínimos; almacenamiento seguro; validación de archivos; sanitización de HTML; protección ante EPUB maliciosos, path traversal y ZIP bombs; límites de procesamiento; validación e integridad de modelos con hashes; HTTPS; protección de claves; errores seguros; respaldos seguros. Sin claves ni credenciales en GitHub. No transmitir documentos, voz ni datos personales sin consentimiento. Sin telemetría invasiva. Política de privacidad coherente con el comportamiento real.

## 27. Desarrollo en GitHub y en la nube (prioritario)
Todo lo posible en la nube: código, repositorio, compilación, pruebas unitarias, de integración e instrumentadas con emuladores, análisis estático, verificación de dependencias, documentación, APK, AAB, artefactos, informes, control de versiones. Minimizar el uso de la computadora del propietario. GitHub Actions dentro de las cuotas; **no activar servicios pagos sin autorización**. Configurar workflows, Gradle Wrapper, caché, pruebas, lint, seguridad, artefactos, builds debug, builds release cuando existan credenciales, GitHub Releases. Sin claves de producción en el repositorio; instrucciones para secretos de firma; si no hay claves, APK de pruebas instalable y proceso pendiente documentado.

## 28. Fases
0 Auditoría y viabilidad (repo, recursos, dependencias, motores de voz, licencias, restricciones Android, arquitectura, documentación, pruebas de aceptación; no empezar por lo decorativo). 1 Motor de narración (TTS básico, ≥1 neuronal viable, español latinoamericano, velocidad de síntesis, segmentación, búfer, textos largos, posición). 2 Procesamiento de libros (PDF, EPUB, extracción, capítulos, limpieza, metadatos, OCR, documentos variados). 3 Biblioteca (base de datos, portadas, Cover Finder, búsqueda, filtros, colecciones, importación masiva, 5.000+ registros). 4 Diseño premium (identidad, logo, temas, sistema de diseño, Home, Biblioteca, Reproductor, mini reproductor, Voice Lab, animaciones, visualizadores). 5 Reproducción multimedia (segundo plano, MediaSession, Bluetooth, bloqueo, notificaciones, posición, interrupciones). 6 Modos especiales (auto, caminata, descanso, estudio, inmersivo, Android Auto, tablets). 7 Avanzadas (MP3, ambientales, listas inteligentes, respaldos, estadísticas, comandos de voz). 8 IA (resúmenes, resumen de lo escuchado, voces avanzadas, clonación, evaluación de modelos). 9 Optimización y calidad (pruebas integrales, rendimiento, seguridad, accesibilidad, memoria, batería, estabilidad, errores). 10 Distribución (APK, AAB, documentación, manual, privacidad, recursos comerciales, capturas reales, material gráfico, Google Play).
Cada fase con criterios verificables; no declarar terminada una fase con funciones críticas simuladas o errores bloqueantes.

## 29. Pruebas obligatorias
PDF con texto, escaneado, con columnas, con encabezados repetidos; EPUB con capítulos, imágenes, notas, caracteres especiales; libros de 500+ páginas; DOCX; HTML; FB2; MP3; M4B; archivos dañados; documentos protegidos; duplicados; biblioteca de 5.000+; interrupción de síntesis; cambio de narrador; cambio de velocidad; restauración de progreso; modo avión; falta de almacenamiento; descargas interrumpidas; pérdida de conexión; cierre inesperado; reinicio; cambio de orientación; pantalla bloqueada; reproducción prolongada; memoria; exportación MP3; restauración de respaldos. Usar dominio público, archivos propios y sintéticos. Batería, calidad acústica, Bluetooth real, temperatura y Android Auto físico en dispositivos reales. Distinguir: ejecutadas y aprobadas, ejecutadas y fallidas, automatizadas, pendientes, que requieren hardware físico.

## 30. Documentación del repositorio
README, ARCHITECTURE, ROADMAP, PROJECT_STATUS, BUILD_INSTRUCTIONS, TEST_REPORT, PERFORMANCE_REPORT, VOICE_ENGINE_COMPARISON, MODEL_LICENSES, THIRD_PARTY_NOTICES, SECURITY, PRIVACY_POLICY, USER_MANUAL, CHANGELOG, KNOWN_ISSUES, RELEASE_CHECKLIST, GOOGLE_PLAY_CHECKLIST. PROJECT_STATUS siempre actualizado para retomar en sesiones nuevas. Estados: pendiente, en desarrollo, implementada, probada, experimental, bloqueada. Evidencia verificable para lo declarado como probado.

## 31. Entregables finales
Código completo; repositorio organizado; APK instalable; AAB para firma o distribución; compilación automatizada; pruebas; informes técnicos; manual de usuario; manual de compilación; logo y recursos originales; capturas reales; documentación de voces; catálogo de modelos; licencias y atribuciones; política de privacidad; material comercial; funciones implementadas; limitaciones reales; instrucciones de publicación; plan de mantenimiento y mejoras.

## 32. Directivas finales
Autonomía, criterio profesional y detalle. Implementar, compilar, probar y corregir, no solo describir. Sin botones que no funcionen, resultados inventados, dependencias inexistentes, errores ocultos ni funciones experimentales declaradas como implementadas. No sacrificar calidad visual ni estabilidad. Sin gastos recurrentes, publicaciones comerciales ni contrataciones sin autorización. No pedir intervención local si hay alternativa en GitHub o CI/CD.
Ante un problema: investigar la causa, analizar alternativas, elegir la mejor, implementarla, probar y documentar. Si algo es inviable, desarrollar una alternativa razonable y documentar la limitación.
Tres rasgos distintivos: **NATURALIDAD DE VOZ · ESTÉTICA PREMIUM · FUNCIONALIDAD REAL.** El objetivo no es un simple lector TTS, sino una plataforma personal de audiolibros de calidad profesional.

**Instrucción de inicio**: examinar el repositorio, ejecutar la FASE 0, crear la estructura documental, establecer la arquitectura, investigar y validar motores de síntesis para Android y comenzar la implementación progresiva. El repositorio GitHub es la fuente principal de verdad.
