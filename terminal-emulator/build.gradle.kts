plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "com.termux.emulator"

    compileSdk {
        version = release(providers.gradleProperty("compileSdkVersion").get().toInt()) {
            minorApiLevel = providers.gradleProperty("compileSdkMinorVersion").get().toInt()
        }
    }
    ndkVersion = System.getenv("JITPACK_NDK_VERSION") ?: providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()

        externalNativeBuild {
            ndkBuild {
                cFlags.addAll(
                    listOf("-std=c11", "-Wall", "-Wextra", "-Werror", "-Os", "-fno-stack-protector", "-Wl,--gc-sections"),
                )
            }
        }

        ndk {
            abiFilters.add("arm64-v8a")
            if (System.getenv("TERMUX_BASELINE_PROFILE_X86_64") == "1") {
                abiFilters.add("x86_64")
            }
        }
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

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/jni/Android.mk")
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

tasks.withType<Test>().configureEach {
    testLogging {
        events("started", "passed", "skipped", "failed")
    }
}

dependencies {
    implementation(libs.androidx.annotation)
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
                artifactId = "terminal-emulator"
                version = "0.137.1"
                artifact(sourceJar)
            }
        }
    }
}
