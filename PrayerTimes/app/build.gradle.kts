import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.namaz.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.namaz.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Подписываем отладочным ключом, чтобы release-APK можно было сразу установить.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        // traineddata нельзя сжимать — Tesseract читает их как файлы
        noCompress += "traineddata"
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":parser"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.exifinterface)

    implementation(libs.mlkit.text.recognition)
    implementation(libs.tesseract4android)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.junit)
}

/**
 * Скачивает языковые модели Tesseract (rus, tgk, eng) в assets/tessdata, если их там ещё нет.
 * Нужен интернет только при первой сборке. Можно положить файлы вручную — см. README.
 */
val downloadTessdata by tasks.registering {
    val dir = layout.projectDirectory.dir("src/main/assets/tessdata").asFile
    val langs = listOf("rus", "tgk", "eng")
    outputs.files(langs.map { File(dir, "$it.traineddata") })
    doLast {
        dir.mkdirs()
        for (lang in langs) {
            val f = File(dir, "$lang.traineddata")
            if (f.exists() && f.length() > 100_000) continue
            val url = "https://github.com/tesseract-ocr/tessdata_fast/raw/main/$lang.traineddata"
            logger.lifecycle("Скачиваю $url")
            val tmp = File(dir, "$lang.traineddata.part")
            URI(url).toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(f)
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadTessdata) }
