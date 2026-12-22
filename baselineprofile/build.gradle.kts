plugins {
    id("com.android.test")
    id("termux.android-sdk")
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.termux.baselineprofile"

    defaultConfig {
        minSdk = 28
        targetSdk = providers.gradleProperty("targetSdkVersion").get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
