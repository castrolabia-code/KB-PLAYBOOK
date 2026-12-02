import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

// sherpa-onnx no está publicado en Maven Central: se descarga el AAR oficial de GitHub Releases y se
// verifica su SHA-256 antes de usarlo. El archivo queda fuera del control de versiones (third_party/).
val sherpaVersion = "1.13.6"
val sherpaSha256 = "0012d9a28f15bd6fb966b62b70a75da3990512fdccce28b83098248ce4be1698"
val sherpaAar = rootProject.file("third_party/sherpa-onnx/sherpa-onnx-$sherpaVersion.aar")

fun sha256Of(f: File): String = MessageDigest.getInstance("SHA-256").let { md ->
    f.inputStream().use { input ->
        val buf = ByteArray(1 shl 16)
        while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
    }
    md.digest().joinToString("") { "%02x".format(it) }
}

if (!sherpaAar.isFile || sha256Of(sherpaAar) != sherpaSha256) {
    sherpaAar.parentFile.mkdirs()
    val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaVersion/sherpa-onnx-$sherpaVersion.aar"
    logger.lifecycle("Descargando $url")
    val tmp = File(sherpaAar.path + ".tmp")
    URI(url).toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
    val actual = sha256Of(tmp)
    check(actual == sherpaSha256) { "SHA-256 de sherpa-onnx no coincide: $actual" }
    tmp.renameTo(sherpaAar)
}

android {
    namespace = "com.castrolabs.kbplaybook.engine.tts.neural"
    compileSdk = 36
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { lintConfig = rootProject.file("lint.xml") }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":engine-tts"))
    api(project(":engine-voicepack"))
    api(project(":engine-cache"))
    // El AAR se empaqueta en :app (AGP no admite AAR locales dentro de otra biblioteca).
    compileOnly(files(sherpaAar))
    testImplementation(libs.kotlin.test)
}
