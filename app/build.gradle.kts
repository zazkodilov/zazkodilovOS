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
        targetSdk = 34
        versionCode = 430
        versionName = "4.3.0"
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
}