plugins {
    id("com.android.library")
    id("termux.android-sdk")
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.termux.ui.theme"

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    api(composeBom)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
}
