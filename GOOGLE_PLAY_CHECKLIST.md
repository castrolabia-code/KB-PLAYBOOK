# Checklist de Google Play — KB-PLAYBOOK

Requisitos a confirmar en la Play Console vigente al momento de publicar; las políticas cambian.

## Cuenta y app
- [ ] Cuenta de desarrollador de Castro Labs (el pago único de registro requiere autorización del propietario)
- [ ] ID de paquete definitivo: `com.castrolabs.kbplaybook`
- [ ] Play App Signing activado; *upload key* en secretos de CI

## Requisitos técnicos
- [ ] `targetSdk` dentro del mínimo exigido por Play en la fecha de publicación (hoy 36)
- [ ] Android App Bundle (.aab)
- [ ] Servicio en primer plano declarado con tipo `mediaPlayback` y justificación (fase 5)
- [ ] Android Auto: cumplir la calidad para apps multimedia y declararlo en la consola (fase 6)
- [ ] Modelos de voz grandes: descargas desde la app, Play Asset Delivery o paquetes externos verificados (decidir en la fase 1)

## Ficha
- [ ] Título "KB-PLAYBOOK: Smart Audiobook Player", descripciones ES/EN
- [ ] Icono 512×512 y gráfico destacado 1024×500 a partir de los vectores originales
- [ ] Capturas reales de teléfono y tablet (sin maquetas)
- [ ] Clasificación de contenido
- [ ] Sección **Seguridad de los datos** coherente con `PRIVACY_POLICY.md`
- [ ] URL pública de la política de privacidad

## Monetización (fase PRO)
- [ ] Google Play Billing para el pago único (producto in-app no consumible)
- [ ] Sin compras simuladas en producción; la variante de desarrollo queda fuera de Play
- [ ] Revisar la compatibilidad de la licencia elegida (D-001) con la distribución en Play
