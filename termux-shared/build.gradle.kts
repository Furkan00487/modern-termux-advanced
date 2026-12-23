plugins {
    id("com.android.library")
    id("termux.android-sdk")
    `maven-publish`
}

android {
    namespace = "com.termux.shared"

    ndkVersion = System.getenv("JITPACK_NDK_VERSION") ?: providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        externalNativeBuild {
            cmake {
                arguments.add("-DANDROID_STL=c++_static")
                abiFilters.add("arm64-v8a")
                if (System.getenv("TERMUX_BASELINE_PROFILE_X86_64") == "1") {
                    abiFilters.add("x86_64")
                }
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

    compileOptions {
        // Flag to enable support for the new language APIs
        isCoreLibraryDesugaringEnabled = true

        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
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
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core)
    implementation(libs.material)
    implementation(libs.guava.android)
    implementation(libs.markwon.core)
    implementation(libs.markwon.ext.strikethrough)
    implementation(libs.markwon.linkify)
    implementation(libs.markwon.recycler)
    implementation(libs.hiddenapibypass)
    implementation(libs.commons.io)

    implementation(project(":terminal-view"))
    implementation(libs.termux.am.library)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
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
                artifactId = "termux-shared"
                version = providers.gradleProperty("appVersionName").get()
                artifact(sourceJar)
            }
        }
    }
}
