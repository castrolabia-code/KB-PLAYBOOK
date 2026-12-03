pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    // KSP se toma de Maven Central (artefacto real) en lugar del marcador del portal de plugins,
    // que falló de forma intermitente en CI.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.google.devtools.ksp") {
                useModule("com.google.devtools.ksp:symbol-processing-gradle-plugin:${requested.version}")
            }
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "KB-PLAYBOOK"

include(":app")
include(":core-model")
include(":core-design")
include(":engine-text")
include(":engine-tts")
include(":engine-cache")
include(":engine-voicepack")
include(":engine-tts-neural")
include(":engine-documents")
include(":engine-documents-pdf")
include(":core-database")
include(":engine-metadata")
include(":core-audio")
include(":engine-summarization")
