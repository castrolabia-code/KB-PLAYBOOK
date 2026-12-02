# Problemas conocidos y limitaciones — KB-PLAYBOOK

| ID | Descripción | Impacto | Plan |
|---|---|---|---|
| KI-001 | La app es solo un diagnóstico: no importa libros ni tiene reproductor, biblioteca ni Voice Lab | Esperado en la fase 0 | Fases 1 a 4 |
| KI-002 | El motor neuronal no está integrado | Solo se escucha la voz del TTS del sistema | Fase 1: integración en la app (D-001) |
| KI-003 | La narración usa `TextToSpeech.speak`: no hay caché, segundo plano ni PCM para visualizadores | Detener la app corta la narración | Fase 1 (caché a WAV) y fase 5 (Media3) |
| KI-004 | El segmentador no distingue "etc." a mitad de oración seguido de un nombre propio; corta ahí | Pausa de más en casos raros | Ajustable con abreviaturas por idioma y por libro |
| KI-005 | En emuladores de CI puede no haber voces en español instaladas | La prueba instrumentada informa el estado real y no falla por eso | La narración audible se valida en un dispositivo real |
| KI-006 | Cadena con AGP 8.13 + Compose 1.11; Compose 1.12+ exige AGP 9.1 y SDK 37 | Ninguno funcional | Migración dedicada (D-002) |
| KI-007 | `huggingface.co` no está permitido en el entorno de desarrollo en la nube | No se pudieron leer las MODEL_CARD de las voces | Habilitar el host o verificarlas desde CI en la fase 1 |
