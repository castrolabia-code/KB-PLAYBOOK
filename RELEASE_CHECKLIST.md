# Checklist de release — KB-PLAYBOOK

Marcar cada punto con su evidencia (enlace a CI, captura o informe). No se publica con puntos abiertos
sin una excepción registrada en `DECISIONS.md`.

## Código y build
- [ ] CI verde en `main` (build, unit, lint, instrumentadas API 29 y la más reciente)
- [ ] `versionCode` incrementado y `versionName` semántico
- [ ] AAB firmado con la *upload key* desde secretos de CI; nunca desde el repositorio
- [ ] Mapping de R8 guardado como artefacto del release
- [ ] Sin funciones simuladas ni botones inactivos (revisión de pantallas)

## Legal
- [ ] Licencia del proyecto definida (D-001)
- [ ] `THIRD_PARTY_NOTICES.md` y `MODEL_LICENSES.md` completos, con la fuente primaria de cada licencia
- [ ] Pantalla "Licencias" dentro de la app
- [ ] `PRIVACY_POLICY.md` publicada en una URL pública y coherente con el comportamiento real

## Calidad
- [ ] `TEST_REPORT.md` actualizado: aprobadas, fallidas, pendientes y las que requieren hardware
- [ ] `PERFORMANCE_REPORT.md` con mediciones reales (3, 4 y 6+ GB de RAM)
- [ ] Prueba física: Bluetooth, auto, pantalla bloqueada, batería
- [ ] Accesibilidad: TalkBack, tamaño de fuente 200 %, contraste

## Publicación
- [ ] `CHANGELOG.md` y notas de versión ES/EN
- [ ] GitHub Release con APK y AAB y sus hashes SHA-256
- [ ] `GOOGLE_PLAY_CHECKLIST.md` completo
