# Problemas conocidos y limitaciones — KB-PLAYBOOK

| ID | Descripción | Impacto | Plan |
|---|---|---|---|
| KI-001 | La interfaz es un laboratorio: importa y narra libros, pero todavía no tiene las 5 secciones finales (Home, Library, Player, Voice Lab, Settings) | Esperado | Fases 3 y 4 |
| KI-002 | La mayoría de las voces Piper en español derivan de un corpus no comercial (lessac) | No aptas para la versión comercial | D-008: limitar el catálogo comercial o reentrenar voces |
| KI-003 | La narración se detiene si la app pasa a segundo plano y el sistema la cierra (todavía no hay servicio multimedia) | Interrumpe la escucha con la pantalla apagada | Fase 5 (`MediaSessionService`) |
| KI-004 | El segmentador no distingue "etc." a mitad de oración seguido de un nombre propio; corta ahí | Pausa de más en casos raros | Ajustable con abreviaturas por idioma y por libro |
| KI-005 | En emuladores de CI puede no haber voces en español instaladas | La prueba instrumentada informa el estado real y no falla por eso | La narración audible se valida en un dispositivo real |
| KI-006 | Cadena con AGP 8.13 + Compose 1.11; Compose 1.12+ exige AGP 9.1 y SDK 37 | Ninguno funcional | Migración dedicada (D-002) |
| KI-007 | `huggingface.co` no está permitido en el entorno de desarrollo en la nube | No se pudieron leer las MODEL_CARD de las voces | Habilitar el host o verificarlas desde CI en la fase 1 |
| KI-008 | Las descargas de voces dependen de que la pantalla siga abierta (las maneja el ViewModel) | Una descarga larga se corta si se cierra la app, pero se reanuda donde quedó | Mover a WorkManager con notificación (fase 3 o 4) |
| KI-009 | Kokoro es unas 15 veces más lenta que Piper en CPU | En teléfonos modestos puede no alcanzar tiempo real | Modo preparado (fase 1+) y perfiles de rendimiento (fase 9) |
| KI-010 | Con la voz del sistema, la pausa entre párrafos la decide el motor | Pausas menos uniformes que con voces neuronales | Analizar el WAV generado y agregar silencio (fase 4) |
| KI-011 | El debug APK pesa 60 a 74 MB por arquitectura | Descarga grande para pruebas | El AAB de Play entrega unos 30 MB por dispositivo; minificación en release |
| KI-012 | Detección de columnas en PDF: se respeta el orden del flujo del PDF; en el OCR se usa una heurística de 2 columnas | Libros con maquetación compleja pueden leerse en desorden | Desactivable; mejorar con libros reales (fase 9) |
| KI-013 | Las notas al pie de EPUB se omiten de la narración (no se leen al final del capítulo) | No se escuchan las notas | Opción "leer notas al final del capítulo" (fase 4) |
| KI-014 | OCR solo para alfabeto latino (es, en, pt, fr, it, de) y unos 11 MB extra por ABI | Sin OCR para otros alfabetos | Módulo bajo demanda (fase 9) |
| KI-015 | Los números romanos y las abreviaturas se leen como los interpreta el motor de voz | Pronunciación a veces literal ("cap.") | Mitigado: diccionario de pronunciación del usuario (fase 8); no hay reglas predefinidas |
| KI-016 | MP3 y M4B se detectan pero todavía no se importan | Los audiolibros existentes no se pueden escuchar aún | Fase 3 (biblioteca con Media3) |
| KI-017 | Capítulos de MP3 (ID3 CHAP) no se leen; los MP3 de una carpeta sí se tratan como capítulos | Un MP3 único con capítulos internos se reproduce como un solo capítulo | Lector ID3 CHAP (fase 7) |
| KI-018 | La importación masiva corre en el ámbito de la app, sin servicio en primer plano | Si Android cierra la app en segundo plano, una importación muy grande se corta | Servicio en primer plano o WorkManager (fase 5) |
| KI-019 | El recorte de portadas es automático (centro, 2:3); no hay recorte manual | Algunas imágenes propias pueden recortarse de más | Editor de recorte (fase 4) |
| KI-020 | Sin vista de "estanterías virtuales" en la Biblioteca (sí cuadrícula, lista y 3 tamaños) | Falta una vista de la especificación | Fase 9 (pulido) |
| KI-021 | Los iconos de navegación y controles son glifos tipográficos (⌂ ▦ ◉ ⚙ ⏮ ⏭), no un set de iconos vectoriales propio | Estética menos refinada que el resto | Set de iconos vectoriales originales (fase 9) |
| KI-022 | ~~Android Auto sin biblioteca navegable~~ **Resuelto en la fase 6** (D-023) | — | — |
| KI-023 | En la voz sintetizada, tiempos y duración son estimados (~15 caracteres por segundo) y se marcan con "≈" | El tiempo restante puede no ser exacto | Medir la duración real del audio en caché (fase 9) |
| KI-024 | Las pruebas de llamadas, auriculares desconectados, Bluetooth real y GPS no se pueden automatizar en el emulador de CI | Comportamiento verificado solo por configuración de ExoPlayer | Prueba física del propietario (ver TEST_REPORT) |
| KI-025 | Al quitar la app de recientes sin estar reproduciendo, el servicio se detiene; reproduciendo, continúa con su notificación | Comportamiento estándar de Android | — |
| KI-026 | Android Auto se probó con un navegador multimedia real en el emulador, no en un auto ni con el Desktop Head Unit | Diseño de la pantalla del auto no verificado visualmente | Prueba del propietario en su auto o con DHU |
| KI-027 | Caminata no apaga la pantalla por sí sola (Android no lo permite a las apps); se apaga con el botón o el tiempo de espera del sistema | Ninguno funcional | — |
| KI-028 | Descanso todavía sin sonidos ambientales | Falta parte del modo | Fase 7 |
| KI-029 | En Android 10 y 11 el fondo del modo Inmersivo no se desenfoca (solo se oscurece) | Estético | — |
| KI-030 | El modo Estudio no está disponible para audiolibros MP3/M4B (no tienen texto) | Esperado | — |
| KI-031 | Las listas del auto muestran hasta 100 libros por sección; el resto se encuentra con la búsqueda por voz | Bibliotecas muy grandes | Paginación por letras (fase 9) |
| KI-032 | Exportación en M4A (AAC), no MP3 | Algunos equipos viejos solo leen MP3 | D-024, decisión del propietario |
| KI-033 | La exportación corre con WorkManager sin notificación propia; Android puede pausarla y se reanuda donde quedó | Exportaciones largas pueden tardar más | Servicio en primer plano con notificación (fase 9) |
| KI-034 | La exportación no aplica la velocidad elegida (se exporta a 1×) ni mezcla los sonidos ambientales | Menos opciones que la especificación | Fase 9 |
| KI-035 | En Android 10 y 11 casi nunca hay reconocimiento de voz sin conexión: las órdenes de voz piden permiso para usar el reconocimiento en línea | Privacidad: depende del consentimiento | — |
| KI-036 | Restaurar en otro teléfono sin "incluir archivos" no recupera los libros (no tiene sus archivos): se informa cuántos faltan | Hay que volver a importarlos | — |
| KI-037 | Los sonidos ambientales son sintéticos; su realismo depende del gusto (bosque y noche son los más simples) | Estético | Ajustar con la opinión del propietario |
| KI-038 | El resumen es extractivo: con diálogos muy fragmentados o libros técnicos puede elegir frases poco representativas | Calidad variable | Evaluar modelos generativos locales (D-029) |
| KI-039 | KB My Voice: el modelo español ya está convertido y verificado, pero no publicado; sin él no se puede escuchar ni usar Mi voz | Función parcial (grabar, revisar, guardar y borrar sí funcionan) | D-030, publicación pendiente del propietario |
| KI-040 | La delegación `by` de Kotlin no reenvía los métodos `default` de interfaces Java: un `Player.Listener` envuelto perdía `onIsPlayingChanged` y los controles externos no veían "reproduciendo" | Corregido con `CommandsListener` (reenvío explícito y prueba por reflexión) | — |
| KI-041 | La traza ONNX congela la longitud del codificador de voz de Pocket TTS (también en el modelo inglés oficial de sherpa-onnx, que siempre devuelve 13 cuadros) | Las referencias deben durar exactamente lo exportado: 10 s | Exportar con eje dinámico si el exportador lo permite |
| KI-052 | Pausas largas tras ~35 min de narración (informado por el propietario, "el búfer llega a ~512 MB") | **Corregido, sin confirmar en el teléfono**: la cola del reproductor guardaba todas las frases escuchadas desde el inicio y crecía sin límite; ahora conserva 2 min hacia atrás. La causa exacta en el S23 FE no está medida | Voice Lab muestra memoria, frases en cola y pausas por falta de audio para comprobarlo |
| KI-053 | Supertonic hacía una pausa en la "y" de los números compuestos ("mil quinientos cuarenta … cinco") | **Corregido**: Supertonic recibe la grafía simple admitida por la RAE ("cuarentaicinco"); medición antes/después en CI (`anios_supertonic_m1.txt`) | Escuchar en el teléfono |
| KI-051 | ~~Calentamiento con Supertonic M1 (S23 FE)~~ | **Resuelto** (2026-12-21): el propietario confirmó en su S23 FE que con el APK de la fase 9.1 "ya no calienta" (narración, pausa y pantalla apagada). Confirmación cualitativa, sin temperaturas medidas | Si vuelve a pasar, usar "Medir en este teléfono" y el diagnóstico de Voice Lab |
| KI-050 | Lector: no hay lectura en desplazamiento continuo, solo por páginas | Quien prefiere desplazar no tiene la opción | Implementarlo sobre el mismo paginador (fase posterior) |
| KI-049 | KB Smart Pronunciation: casos ambiguos se leen sin interpretar (p. ej. "3:16" sin contexto se lee "tres dieciséis", "I" sola no se toma como romano; siglas pronunciables sin puntos como "UOM" se dejan como palabra) y solo español | Algunas expresiones no se leen del modo más natural | Reglas personalizables en Voice Lab; más contextos si el propietario encuentra casos |
| KI-048 | El workflow `myvoice-device` depende del artefacto `myvoice-es-pack` de la ejecución 47077606946, que venció | Ese workflow falla sin relación con el código | Volver a correr `myvoice-export` para regenerar el paquete o publicarlo como Release (decisión del propietario) |
| KI-047 | ~~Lector: no pasa páginas con las teclas de volumen~~ | **Resuelto** (2026-12-20): opción en Ajustes → Pasar páginas | — |
| KI-046 | Lector de PDF: la correspondencia entre página original y texto adaptable (y "Escuchar desde aquí" en un PDF) es proporcional | Puede caer unas líneas antes o después | Guardar la página de origen de cada párrafo al extraer el PDF |
| KI-045 | Lector de EPUB: muestra el texto sin imágenes, cursivas ni tablas; selección por oraciones, no por letras | Libros ilustrados se ven solo como texto | Conservar estilos e imágenes en la extracción (cambio del modelo de documento) |
| KI-044 | Voz de diálogos: no distingue personajes entre sí (todos los diálogos usan la misma voz) ni detecta comillas rectas ("); solo voces del mismo paquete | Asignación simple | Voces por personaje si se piden (necesita identificar hablantes) |
| KI-043 | El diccionario de pronunciación no entra en los respaldos ni admite reglas por libro | Hay que recrearlo en otro teléfono | Agregarlo al respaldo; reglas por libro si se piden |
| KI-042 | Pocket TTS int8 va a RTF ≈1,15 en CPU de CI (4 hilos) y 0,84–1,14 en el emulador con 1 hilo; en teléfonos reales no está medido | Mi voz puede no generar en tiempo real | Medir en dispositivo; precalcular más adelante o probar menos pasos |
