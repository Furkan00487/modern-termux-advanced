plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "com.termux.view"
    compileSdk {
        version = release(providers.gradleProperty("compileSdkVersion").get().toInt()) {
            minorApiLevel = providers.gradleProperty("compileSdkMinorVersion").get().toInt()
        }
    }

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()
        testInstrumentationRunner = "android.support.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    publishing {
        multipleVariants {
            withSourcesJar()
            withJavadocJar()
            allVariants()
        }
    }
}

dependencies {
    implementation(libs.androidx.annotation)
    api(project(":terminal-emulator"))

    testImplementation(libs.junit)
}

val sourceJar = tasks.register<Jar>("sourceJar") {
    from(files("src/main/java"))
    archiveClassifier.set("sources")
}

afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                from(components["default"])
                groupId = "com.termux"
                artifactId = "terminal-view"
                version = "0.137.0"
                artifact(sourceJar)
            }
        }
    }
}
