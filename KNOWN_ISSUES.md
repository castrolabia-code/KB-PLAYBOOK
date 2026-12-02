# Problemas conocidos y limitaciones — KB-PLAYBOOK

| ID | Descripción | Impacto | Plan |
|---|---|---|---|
| KI-001 | La app es solo un diagnóstico: no importa libros ni tiene reproductor, biblioteca ni Voice Lab | Esperado en la fase 0 | Fases 1 a 4 |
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
