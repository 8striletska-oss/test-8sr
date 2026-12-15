plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Налаштування беруться зі змінних оточення (у GitHub Actions — із secrets і variables репозиторію).
fun env(name: String, default: String = ""): String = System.getenv(name)?.takeIf { it.isNotBlank() } ?: default
val versionNum = env("VERSION_CODE", "1").toInt()
val keystoreFile = env("KEYSTORE_FILE")

android {
    namespace = "info.sr8.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "info.sr8.app"
        minSdk = 26
        targetSdk = 35
        versionCode = versionNum
        versionName = "1.0.$versionNum"
        // Лише телефонні архітектури: мапа має нативні бібліотеки, так APK менший.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        buildConfigField("String", "API_BASE", "\"${env("API_BASE", "https://8sr.info/test/api/")}\"")
        // Стиль мапи (MapLibre). На тесті — OpenFreeMap, у проді — свій сервер тайлів.
        buildConfigField("String", "MAP_STYLE", "\"${env("MAP_STYLE", "https://tiles.openfreemap.org/styles/liberty")}\"")
        // Посилання з WhatsApp на екрани застосунку: https://<APP_LINK_HOST><APP_LINK_PATH>/?o=...
        val linkHost = env("APP_LINK_HOST", "8sr.info")
        val linkPath = env("APP_LINK_PATH", "/test/app")
        manifestPlaceholders["appLinkHost"] = linkHost
        manifestPlaceholders["appLinkPath"] = linkPath
    }

    signingConfigs {
        create("release") {
            if (keystoreFile.isNotEmpty()) {
                storeFile = file(keystoreFile)
                storePassword = env("KEYSTORE_PASSWORD")
                keyAlias = env("KEY_ALIAS", "postachannia")
                keyPassword = env("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystoreFile.isNotEmpty()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        resources.excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Мапа і MGRS
    implementation("org.maplibre.gl:android-sdk:11.8.0")
    implementation("mil.nga:mgrs:2.1.3")
}
