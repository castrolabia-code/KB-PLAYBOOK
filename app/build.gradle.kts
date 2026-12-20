import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.castrolabs.kbplaybook"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.castrolabs.kbplaybook"
        minSdk = 29
        targetSdk = 36
        versionCode = 8
        versionName = "0.8.0-fase7"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // La evidencia (capturas, informes de RTF) se guarda con TestStorage y AGP la copia a build/outputs.
        testInstrumentationRunnerArguments["useTestStorageService"] = "true"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            // Sin claves de producción en el repositorio. La firma se configura en CI con secretos.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // x86 de 32 bits se omite: no hay teléfonos actuales con esa ABI (también reduce el AAB).
    packaging { jniLibs { excludes += "lib/x86/**" } }
    // Un APK por arquitectura para instalar a mano (el AAB ya se divide solo en Google Play).
    splits {
        abi {
            // AGP no admite splits al generar el AAB (issuetracker 402800800).
            isEnable = gradle.startParameter.taskNames.none { it.contains("bundle", ignoreCase = true) }
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
    lint {
        lintConfig = rootProject.file("lint.xml")
        abortOnError = true
        warningsAsErrors = false
        xmlReport = true
        htmlReport = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core-design"))
    implementation(project(":engine-text"))
    implementation(project(":engine-tts"))
    implementation(project(":engine-tts-neural"))
    implementation(project(":engine-documents-pdf"))
    implementation(project(":core-database"))
    implementation(project(":engine-metadata"))
    implementation(project(":core-audio"))
    implementation(project(":engine-summarization"))
    implementation(libs.paging.compose)
    // Descargado y verificado por :engine-tts-neural (ver su build.gradle.kts).
    implementation(files(rootProject.file("third_party/sherpa-onnx/sherpa-onnx-1.13.6.aar")))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.work.runtime.ktx)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    testImplementation(libs.kotlin.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.services.storage)
    androidTestUtil(libs.androidx.test.services)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.pdfbox.android) // solo para generar un PDF sintético en ReaderUiTest
    debugImplementation(libs.compose.ui.test.manifest)
}
