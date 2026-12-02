pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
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
