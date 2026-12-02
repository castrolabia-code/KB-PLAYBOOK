import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.castrolabs.kbplaybook.engine.tts"
    compileSdk = 36
    defaultConfig { minSdk = 29 }
    lint { lintConfig = rootProject.file("lint.xml") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core-model"))
    api(libs.kotlinx.coroutines.android)
    testImplementation(libs.kotlin.test)
}
