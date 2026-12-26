import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.Locale
import java.util.regex.Pattern
import java.util.stream.Collectors

plugins {
    id("com.android.application")
    id("termux.android-sdk")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

// The packageVariant defines the bootstrap variant that will be included in the app APK.
// This must be supported by com.termux.shared.termux.TermuxBootstrap.PackageVariant or app will
// crash at startup. Only "apt-android-7" is supported since minSdk is 24.
val packageVariant = System.getenv("TERMUX_PACKAGE_VARIANT") ?: "apt-android-7"
if (packageVariant != "apt-android-7") {
    throw GradleException("Unsupported TERMUX_PACKAGE_VARIANT \"$packageVariant\" (only \"apt-android-7\" is supported)")
}
val bootstrapMinSdk = providers.gradleProperty("minSdkVersion").get().toInt()
val bootstrapMinRelease = "7.0"
val bootstrapMaxSdk = 0
val bootstrapMaxRelease = ""

extra["packageVariant"] = packageVariant
extra["bootstrapMinSdk"] = bootstrapMinSdk
extra["bootstrapMinRelease"] = bootstrapMinRelease
extra["bootstrapMaxSdk"] = bootstrapMaxSdk
extra["bootstrapMaxRelease"] = bootstrapMaxRelease

val appVersionName = System.getenv("TERMUX_APP_VERSION_NAME") ?: ""
val splitAPKsForDebugBuilds = System.getenv("TERMUX_SPLIT_APKS_FOR_DEBUG_BUILDS") ?: "1"
val splitAPKsForReleaseBuilds = System.getenv("TERMUX_SPLIT_APKS_FOR_RELEASE_BUILDS") ?: "1"
val includeX64 = System.getenv("TERMUX_BASELINE_PROFILE_X86_64") == "1"
val targetAbis = if (includeX64) listOf("arm64-v8a", "x86_64") else listOf("arm64-v8a")

android {
    namespace = "com.termux"

    ndkVersion = System.getenv("JITPACK_NDK_VERSION") ?: providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()
        targetSdk = providers.gradleProperty("targetSdkVersion").get().toInt()
        versionCode = providers.gradleProperty("appVersionCode").get().toInt()
        versionName = appVersionName.ifEmpty { providers.gradleProperty("appVersionName").get() }

        validateVersionName(versionName!!)

        applicationId = "com.termux"

        buildConfigField("String", "TERMUX_PACKAGE_VARIANT", "\"$packageVariant\"") // Used by TermuxApplication class
        buildConfigField("int", "TERMUX_APP__BOOTSTRAP_MIN_SDK", "$bootstrapMinSdk")
        buildConfigField("String", "TERMUX_APP__BOOTSTRAP_MIN_RELEASE", "\"$bootstrapMinRelease\"")
        buildConfigField("int", "TERMUX_APP__BOOTSTRAP_MAX_SDK", "$bootstrapMaxSdk")
        buildConfigField("String", "TERMUX_APP__BOOTSTRAP_MAX_RELEASE", "\"$bootstrapMaxRelease\"")

        manifestPlaceholders["TERMUX_PACKAGE_NAME"] = "com.termux"
        manifestPlaceholders["TERMUX_APP_NAME"] = "Modern Termux"
        manifestPlaceholders["TERMUX_API_APP_NAME"] = "Termux:API"
        manifestPlaceholders["TERMUX_BOOT_APP_NAME"] = "Termux:Boot"
        manifestPlaceholders["TERMUX_FLOAT_APP_NAME"] = "Termux:Float"
        manifestPlaceholders["TERMUX_STYLING_APP_NAME"] = "Termux:Styling"
        manifestPlaceholders["TERMUX_TASKER_APP_NAME"] = "Termux:Tasker"
        manifestPlaceholders["TERMUX_WIDGET_APP_NAME"] = "Termux:Widget"

        externalNativeBuild {
            cmake {
                abiFilters.addAll(targetAbis)
            }
        }

        splits {
            abi {
                isEnable = (
                    (gradle.startParameter.taskNames.any { it.contains("Debug") } && splitAPKsForDebugBuilds == "1") ||
                        (gradle.startParameter.taskNames.any { it.contains("Release") } && splitAPKsForReleaseBuilds == "1")
                    )
                reset()
                include(*targetAbis.toTypedArray())
                isUniversalApk = false
            }
        }
    }

    signingConfigs {
        create("release") {
            val ksBase64 = System.getenv("KEYSTORE_BASE64")
            val ksPass = System.getenv("KEYSTORE_PASSWORD")
            val ksAlias = System.getenv("KEYSTORE_ALIAS")
            if (!ksBase64.isNullOrEmpty() && !ksPass.isNullOrEmpty() && !ksAlias.isNullOrEmpty()) {
                val ksFile = File(rootProject.projectDir, ".signing/release.p12")
                if (!ksFile.exists()) {
                    ksFile.parentFile.mkdirs()
                    ksFile.writeBytes(Base64.getMimeDecoder().decode(ksBase64))
                }
                storeFile = ksFile
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = ksPass
            }
        }
    }

    buildTypes {
        getByName("release") {
            if (signingConfigs.getByName("release").storeFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }

        getByName("debug") {
        }
    }

    compileOptions {
        // Flag to enable support for the new language APIs
        isCoreLibraryDesugaringEnabled = true

        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    lint {
        disable.add("ProtectedPermissions")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging {
                    exceptionFormat = TestExceptionFormat.FULL
                    events("failed")
                    showExceptions = true
                    showCauses = true
                    showStackTraces = true
                }
            }
        }
    }

    sourceSets {
        matching { it.name in setOf("debug", "release", "nonMinifiedRelease", "benchmarkRelease") }.configureEach {
            jniLibs.directories.add(layout.buildDirectory.dir("generated/modernApiJniLibs/$name").get().asFile.absolutePath)
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

baselineProfile {
    dexLayoutOptimization = true
}

listOf("debug", "release", "nonMinifiedRelease", "benchmarkRelease").forEach { variantName ->
    val variantCap = variantName.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
    }
    val outBaseDir = layout.buildDirectory.dir("generated/modernApiJniLibs/$variantName")
    val cxxVariantDir = if (variantName == "debug") "Debug" else "RelWithDebInfo"
    val cxxDir = layout.buildDirectory.dir("intermediates/cxx/$cxxVariantDir")
    val abisToPackage = targetAbis.toList()
    val copyTask = tasks.register("package${variantCap}ModernApiExecutable") {
        dependsOn("externalNativeBuild$variantCap")
        outputs.dir(outBaseDir)
        val taskCxxDir = cxxDir
        val taskOutBaseDir = outBaseDir
        doLast {
            val cxxRoot = taskCxxDir.get().asFile
            for (abi in abisToPackage) {
                var found: Path? = null
                if (cxxRoot.exists()) {
                    Files.walk(cxxRoot.toPath()).use { stream ->
                        val allMatches = stream.filter { p ->
                            p.fileName.toString() == "modern-termux-api" &&
                                Files.isRegularFile(p) &&
                                p.toString().contains("/$abi/")
                        }.collect(Collectors.toList())
                        found = allMatches.find { p -> p.toString().contains("/obj/$abi/") }
                            ?: allMatches.find { p -> p.toString().contains("/lib/$abi/") }
                            ?: allMatches.firstOrNull()
                    }
                }
                val matchedPath = found
                    ?: throw GradleException("Built modern-termux-api executable for $abi not found under $cxxRoot")
                val destDir = File(taskOutBaseDir.get().asFile, abi)
                destDir.mkdirs()
                val destFile = File(destDir, "libmodern-termux-api.so")
                Files.copy(
                    matchedPath,
                    destFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        }
    }
    tasks.matching { it.name == "merge${variantCap}JniLibFolders" || it.name == "merge${variantCap}NativeLibs" }
        .configureEach {
            dependsOn(copyTask)
        }
}

dependencies {
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.drawerlayout)
    implementation(libs.material)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    testImplementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.material3.adaptive.navigation3)
    implementation(libs.androidx.navigationevent)
    implementation(libs.androidx.navigationevent.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.core)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.androidx.compose.ui.test.junit4)

    implementation(libs.guava.android)
    implementation(libs.listenablefuture)

    implementation(project(":terminal-view"))
    implementation(project(":termux-shared"))
    implementation(project(":ui-theme"))
    implementation(project(":x11"))
    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(files(rootProject.project(":x11").layout.buildDirectory.file("intermediates/stub_jar/stub.jar")))
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
}

tasks.register("versionName") {
    doLast {
        print(android.defaultConfig.versionName)
    }
}

fun validateVersionName(versionName: String) {
    // https://semver.org/spec/v2.0.0.html#is-there-a-suggested-regular-expression-regex-to-check-a-semver-string
    // ^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:-((?:0|[1-9]\d*|\d*[a-zA-Z-][0-9a-zA-Z-]*)(?:\.(?:0|[1-9]\d*|\d*[a-zA-Z-][0-9a-zA-Z-]*))*))?(?:\+([0-9a-zA-Z-]+(?:\.[0-9a-zA-Z-]+)*))?$
    val semverRegex = "^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-((?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*)(?:\\.(?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*))*))?(?:\\+([0-9a-zA-Z-]+(?:\\.[0-9a-zA-Z-]+)*))?$"
    if (!Pattern.matches(semverRegex, versionName)) {
        throw GradleException("The versionName '$versionName' is not a valid version as per semantic version '2.0.0' spec in the format 'major.minor.patch(-prerelease)(+buildmetadata)'. https://semver.org/spec/v2.0.0.html.")
    }
}

val appProjectDir = projectDir

tasks.named<Delete>("clean") {
    doLast {
        fileTree(File(appProjectDir, "src/main/cpp")) {
            include("bootstrap-*")
        }.forEach { it.delete() }
    }
}

val bootstrapArchChecksums = buildMap {
    put("aarch64", "72825dd591bf09d412bc0f0f1f911c2971a121d9aa8c67e4651d4a595f651309")
    if (includeX64) {
        put("x86_64", "be1914ff2f2f9fafb87da83c1ab5bfa3e098c4c44f3336e843b0c7759d4ba993")
    }
}

val downloadBootstraps = tasks.register<DownloadBootstrapsTask>("downloadBootstraps") {
    bootstrapVersion.set("2026.12.20-r1%2Bapt.android-7")
    archChecksums.set(bootstrapArchChecksums)
    overlayDir.set(layout.projectDirectory.dir("src/main/bootstrap"))
    xkbAssetZip.set(layout.projectDirectory.file("src/main/assets/xkb.zip"))
    bootstrapOutputs.from(
        bootstrapArchChecksums.keys.flatMap { arch ->
            listOf(
                layout.projectDirectory.file("src/main/cpp/bootstrap-$arch.zip"),
                layout.projectDirectory.file("src/main/cpp/bootstrap-$arch.patched3"),
            )
        },
    )
}

afterEvaluate {
    tasks.named("preBuild") {
        dependsOn(downloadBootstraps)
    }
    tasks.configureEach {
        if (name.startsWith("compile") && (name.endsWith("JavaWithJavac") || name.endsWith("Kotlin"))) {
            dependsOn(downloadBootstraps)
        }
    }
}
