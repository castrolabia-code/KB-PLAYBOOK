# Instrucciones de compilación — KB-PLAYBOOK

## En la nube (recomendado, sin usar tu PC)

Cada push a `main` o `claude/**` ejecuta el workflow `.github/workflows/ci.yml`:

| Job | Qué hace | Artefactos |
|---|---|---|
| `build` | Valida el Gradle Wrapper; compila; corre pruebas unitarias, lint y `bundleRelease` | `KB-PLAYBOOK-debug-apk`, `KB-PLAYBOOK-release-aab-sin-firmar`, `informes-build` |
| `instrumented` (API 29 y 35) | Arranca un emulador x86_64 con KVM (locale es-419) y corre `connectedDebugAndroidTest` | `evidencia-emulador-apiNN` (captura, informe TTS, informes) |

También se puede lanzar a mano: Actions → `ci` → **Run workflow**.

## Localmente (opcional)

Requisitos: JDK 17 o posterior, Android SDK con `platforms;android-36` y `build-tools;36.0.0`.

```bash
echo "sdk.dir=/ruta/al/android-sdk" > local.properties
```

```bash
./gradlew assembleDebug test lint
```

```bash
./gradlew bundleRelease
```

Salidas: `app/build/outputs/apk/debug/app-debug.apk` y `app/build/outputs/bundle/release/app-release.aab` (sin firmar).

## Firma de release (pendiente: no hay claves de producción)

No se versionan claves. Cuando el propietario genere el keystore de producción:

1. Crearlo en un equipo de confianza:
   ```bash
   keytool -genkeypair -v -keystore kbplaybook-release.jks -alias kbplaybook -keyalg RSA -keysize 4096 -validity 10000
   ```
2. En GitHub → Settings → Secrets and variables → Actions, crear:
   `KB_KEYSTORE_BASE64` (contenido de `base64 -w0 kbplaybook-release.jks`), `KB_KEYSTORE_PASSWORD`, `KB_KEY_ALIAS`, `KB_KEY_PASSWORD`.
3. Activar **Play App Signing**: Google guarda la clave de firma de la app y el keystore anterior pasa a ser la *upload key*.
4. Se agregará un job `release` que decodifique el keystore solo en el runner y publique un GitHub Release.

## Entorno verificado

| Componente | Versión |
|---|---|
| Gradle | 8.14.3 (wrapper) |
| Android Gradle Plugin | 8.13.2 |
| Kotlin | 2.3.21 |
| Compose BOM | 2026.06.01 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 29 |
| JDK usado en la sesión de desarrollo | OpenJDK 21.0.13 (bytecode 17) |
| JDK en CI | Temurin 17 |
