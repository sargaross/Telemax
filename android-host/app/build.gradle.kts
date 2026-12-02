plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingStoreFile = System.getenv("TELEMAX_SIGNING_STORE_FILE")
val signingStorePassword = System.getenv("TELEMAX_SIGNING_STORE_PASSWORD")
val signingKeyAlias = System.getenv("TELEMAX_SIGNING_KEY_ALIAS")
val signingKeyPassword = System.getenv("TELEMAX_SIGNING_KEY_PASSWORD")
val hasPersistentSigning = listOf(
    signingStoreFile,
    signingStorePassword,
    signingKeyAlias,
    signingKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "app.telemax.host"
    compileSdk = 36

    defaultConfig {
        // Keep this ID stable: Android uses it to recognize in-place APK updates.
        applicationId = "app.telemax.host"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0"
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
            // Debug is intentionally a separate install from the stable Release app.
            applicationIdSuffix = ".debug"
            // Use Android's standard debug signing key for local and CI debug builds.
        }

        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("persistent")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// Never produce an unsigned or debug-signed Release APK by accident.
tasks.configureEach {
    if (name.startsWith("package", ignoreCase = true) &&
        name.contains("Release", ignoreCase = true)
    ) {
        doFirst {
            if (!hasPersistentSigning) {
                throw GradleException(
                    "Release signing is not configured. Provide the Telemax persistent keystore and all signing credentials."
                )
            }
        }
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}
