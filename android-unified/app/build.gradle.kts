plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.telemax.unified"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.telemax.unified"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-modern"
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
