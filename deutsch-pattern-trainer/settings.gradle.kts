pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central for the large Robolectric runtime jars (central rate-limits them)
        maven("https://maven-central.storage-download.googleapis.com/maven2") { content { includeGroup("org.robolectric") } }
        mavenCentral()
        // sherpa-onnx (offline Piper TTS) is published on JitPack only
        maven("https://jitpack.io") { content { includeGroupByRegex("com\\.github\\.k2-fsa.*") } }
    }
}
rootProject.name = "deutsch-pattern-trainer"
include(":core", ":app")
