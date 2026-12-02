import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.castrolabs.kbplaybook.engine.documents.pdf"
    compileSdk = 36
    defaultConfig {
        minSdk = 29
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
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
    api(project(":engine-documents"))
    implementation(libs.pdfbox.android)
    // OCR local sin conexión (modelo latino incluido en el APK). Ver D-013.
    implementation(libs.mlkit.text.recognition)
    constraints {
        implementation(libs.bouncycastle.bcprov) { because("CVE en la 1.72 transitiva de PdfBox-Android") }
        implementation(libs.bouncycastle.bcpkix) { because("CVE en la 1.72 transitiva de PdfBox-Android") }
        implementation(libs.bouncycastle.bcutil) { because("Alinear con bcprov/bcpkix") }
    }
    implementation(libs.kotlinx.coroutines.android)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlin.test)
}
