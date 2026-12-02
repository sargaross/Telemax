plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingStoreFile = System.getenv("TELEMAX_MODERN_SIGNING_STORE_FILE")
val signingStorePassword = System.getenv("TELEMAX_MODERN_SIGNING_STORE_PASSWORD")
val signingKeyAlias = System.getenv("TELEMAX_MODERN_SIGNING_KEY_ALIAS")
val signingKeyPassword = System.getenv("TELEMAX_MODERN_SIGNING_KEY_PASSWORD")
val hasPersistentSigning = listOf(
    signingStoreFile,
    signingStorePassword,
    signingKeyAlias,
    signingKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "app.telemax.unified"
    compileSdk = 36
    defaultConfig {
        // Keep this ID stable: Android uses it to recognize in-place APK updates.
        applicationId = "app.telemax.unified"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-modern"
    }

    signingConfigs {
        if (hasPersistentSigning) {
            create("persistent") {
                storeFile = file(signingStoreFile!!)
                storeType = "PKCS12"
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
        getByName("release") {
            isDebuggable = false
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // TDLib runtime, generated Java API and Kotlin Flow wrapper.
    implementation("io.github.tdlib-android:core:0.1.3")
    implementation("io.github.tdlib-android:ktx:0.1.3")

    // Required by TelegramTdlibClient for CoroutineScope and StateFlow.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
