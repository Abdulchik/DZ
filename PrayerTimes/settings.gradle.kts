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
        maven("https://jitpack.io") // tesseract4android
    }
}

rootProject.name = "PrayerTimes"
include(":parser")
// Модуль приложения требует Android SDK. Его можно временно отключить,
// чтобы прогнать тесты парсера без SDK: ./gradlew -PparserOnly :parser:test
if (!providers.gradleProperty("parserOnly").isPresent) {
    include(":app")
}
