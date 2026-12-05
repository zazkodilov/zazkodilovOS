plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.zazkodilov.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zazkodilov.launcher"
        minSdk = 26
        targetSdk = 28
        versionCode = 400
        versionName = "4.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
