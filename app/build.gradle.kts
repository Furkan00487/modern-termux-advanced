import org.gradle.api.logging.Logger
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.regex.Pattern
import java.util.stream.Collectors
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

// The packageVariant defines the bootstrap variant that will be included in the app APK.
// This must be supported by com.termux.shared.termux.TermuxBootstrap.PackageVariant or app will
// crash at startup.
// Bootstrap of a different variant must not be manually installed by the user after app installation
// by replacing $PREFIX since app code is dependant on the variant used to build the APK.
// Currently supported values are: [ "apt-android-7" "apt-android-5" ]
val packageVariant = System.getenv("TERMUX_PACKAGE_VARIANT") ?: "apt-android-7" // Default: "apt-android-7"
val bootstrapMinSdk = if (packageVariant == "apt-android-5") 21 else 24
val bootstrapMinRelease = if (packageVariant == "apt-android-5") "5.0" else "7.0"
val bootstrapMaxSdk = if (packageVariant == "apt-android-5") 23 else 0
val bootstrapMaxRelease = if (packageVariant == "apt-android-5") "6.0" else ""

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

    compileSdk {
        version = release(providers.gradleProperty("compileSdkVersion").get().toInt()) {
            minorApiLevel = providers.gradleProperty("compileSdkMinorVersion").get().toInt()
        }
    }
    ndkVersion = System.getenv("JITPACK_NDK_VERSION") ?: providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()
        targetSdk = providers.gradleProperty("targetSdkVersion").get().toInt()
        versionCode = 207
        versionName = "0.137.3"

        if (appVersionName.isNotEmpty()) versionName = appVersionName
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
            ndkBuild {
                cFlags.addAll(
                    listOf("-std=c11", "-Wall", "-Wextra", "-Werror", "-Os", "-fno-stack-protector", "-Wl,--gc-sections"),
                )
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
        ndkBuild {
            path = file("src/main/cpp/Android.mk")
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
    val cxxVariantDir = if (variantName == "debug") "Debug" else "Release"
    val cxxDir = layout.buildDirectory.dir("intermediates/cxx/$cxxVariantDir")
    val copyTask = tasks.register("package${variantCap}ModernApiExecutable") {
        dependsOn("externalNativeBuild$variantCap")
        outputs.dir(outBaseDir)
        doLast {
            val cxxRoot = cxxDir.get().asFile
            for (abi in targetAbis) {
                var found: Path? = null
                if (cxxRoot.exists()) {
                    Files.walk(cxxRoot.toPath()).use { stream ->
                        val allMatches = stream.filter { p ->
                            p.fileName.toString() == "modern-termux-api" &&
                                Files.isRegularFile(p) &&
                                p.toString().contains("/$abi/")
                        }.collect(Collectors.toList())
                        found = allMatches.find { p -> p.toString().contains("/lib/$abi/") }
                            ?: allMatches.find { p -> p.toString().contains("/obj/local/$abi/") }
                            ?: allMatches.firstOrNull()
                    }
                }
                val matchedPath = found
                    ?: throw GradleException("Built modern-termux-api executable for $abi not found under $cxxRoot")
                val destDir = File(outBaseDir.get().asFile, abi)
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
    implementation(libs.androidx.viewpager)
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
    implementation(libs.kotlinx.serialization.core)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.androidx.compose.ui.test.junit4)

    implementation(libs.guava.android)
    implementation(libs.listenablefuture)

    implementation(project(":terminal-view"))
    implementation(project(":termux-shared"))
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

fun patchBootstrapMotd(appProjectDir: File, buildLogger: Logger, zipFile: File) {
    val tempFile = File(zipFile.parentFile, "${zipFile.name}.motd.tmp")
    val trSetupMicrophone = "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
        "if [ \"${'$'}#\" != \"0\" ]; then\n" +
        "\techo 'kullanım: termux-setup-microphone'\n" +
        "\techo 'Mikrofon izninin verildiğinden emin olmak için argümansız çalıştırın'\n" +
        "\texit\n" +
        "fi\n\n" +
        "case \"${'$'}{TERMUX__USER_ID:-}\" in ''|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0;; esac\n\n" +
        "am broadcast --user \"${'$'}TERMUX__USER_ID\" \\\n" +
        "\t-a \"com.termux.app.request_microphone_permission\" \\\n" +
        "\t \"com.termux\" > /dev/null\n"

    val termuxX11Script = "#!/data/data/com.termux/files/usr/bin/bash\n" +
        "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then\n" +
        "  echo \"Headless system detected. Termux:X11 requires standard Android to work.\"\n" +
        "  exit 1\n" +
        "fi\n" +
        "if [ \"${'$'}(getprop ro.build.version.sdk)\" -lt \"24\" ]; then\n" +
        "  echo \"Termux:X11 requires at least Android 7 or newer.\"\n" +
        "  exit 1\n" +
        "fi\n" +
        "[ -z \"${'$'}{LD_LIBRARY_PATH+x}\" ] || export XSTARTUP_LD_LIBRARY_PATH=\"${'$'}LD_LIBRARY_PATH\"\n" +
        "[ -z \"${'$'}{LD_PRELOAD+x}\" ] || export XSTARTUP_LD_PRELOAD=\"${'$'}LD_PRELOAD\"\n" +
        "[ -z \"${'$'}{CLASSPATH+x}\" ] || export XSTARTUP_CLASSPATH=\"${'$'}CLASSPATH\"\n" +
        "APK_PATH=\"/data/data/com.termux/files/usr/libexec/termux-x11/base.apk\"\n" +
        "if [ ! -e \"${'$'}APK_PATH\" ]; then\n" +
        "  APK_PATH=\"${'$'}(env -u LD_LIBRARY_PATH -u LD_PRELOAD /system/bin/pm path com.termux 2>/dev/null | head -n 1 | cut -d: -f2)\"\n" +
        "fi\n" +
        "export CLASSPATH=\"${'$'}APK_PATH\"\n" +
        "unset LD_LIBRARY_PATH LD_PRELOAD\n" +
        "[ -n \"${'$'}(trap -p USR1)\" ] && export TERMUX_X11_NOTIFY_PARENT=1\n" +
        "exec /system/bin/app_process -Xnoimage-dex2oat / --nice-name=\"termux-x11 com.termux ${'$'}*\" com.termux.x11.CmdEntryPoint \"${'$'}@\"\n"

    val termuxX11PrefScript = "#!/data/data/com.termux/files/usr/bin/bash\n" +
        "if [ ! -e /system/bin/getprop ] || [ ! -e /system/bin/app_process ]; then\n" +
        "  echo \"Headless system detected. Termux:X11 requires standard Android to work.\"\n" +
        "  exit 1\n" +
        "fi\n" +
        "if [ \"${'$'}(getprop ro.build.version.sdk)\" -lt \"24\" ]; then\n" +
        "  echo \"Termux:X11 requires at least Android 7 or newer.\"\n" +
        "  exit 1\n" +
        "fi\n" +
        "if [ \"${'$'}(getprop ro.build.version.sdk)\" -ge \"34\" ]; then\n" +
        "  unset LD_LIBRARY_PATH LD_PRELOAD\n" +
        "  APK_PATH=\"/data/data/com.termux/files/usr/libexec/termux-x11/base.apk\"\n" +
        "  if [ ! -e \"${'$'}APK_PATH\" ]; then\n" +
        "    APK_PATH=\"${'$'}(/system/bin/pm path com.termux 2>/dev/null | head -n 1 | cut -d: -f2)\"\n" +
        "  fi\n" +
        "  export CLASSPATH=\"${'$'}APK_PATH\"\n" +
        "  exec /system/bin/app_process -Xnoimage-dex2oat / com.termux.x11.LoriePreferences\\${'$'}Receiver \"${'$'}@\"\n" +
        "fi\n\n" +
        "COMMAND=(\"env\" \"-u\" \"LD_LIBRARY_PATH\" \"-u\" \"LD_PRELOAD\" \"am\" \"broadcast\" \"-a\" \"com.termux.x11.CHANGE_PREFERENCE\" \"-p\" \"com.termux\")\n" +
        "help() {\n  echo \"${'$'}0 [list] {key:value} [{key2:value2}]...\"\n  exit 1\n}\n" +
        "if [ ${'$'}# -eq 0 ]; then help; fi\n" +
        "if [ \"${'$'}1\" = \"list\" ]; then\n" +
        "  \"${'$'}{COMMAND[@]}\" -e list null\n" +
        "  exit ${'$'}?\n" +
        "fi\n" +
        "for arg in \"${'$'}@\"; do\n" +
        "  COMMAND+=(\"-e\" \"${'$'}{arg%%:*}\" \"${'$'}{arg#*:}\")\n" +
        "done\n" +
        "\"${'$'}{COMMAND[@]}\"\n"

    val trMotd = "\u001B[1;34m╔════════════════════════════════════════════════════════╗\n" +
        "║              MODERN TERMUX'A HOŞ GELDİN!               ║\n" +
        "╚════════════════════════════════════════════════════════╝\u001B[0m\n\n" +
        " Paket aramak için:          \u001B[1;32mpkg search <sorgu>\u001B[0m\n" +
        " Paket kurmak için:          \u001B[1;32mpkg install <paket>\u001B[0m\n" +
        " Paketleri güncellemek için: \u001B[1;32mpkg upgrade\u001B[0m\n" +
        " Sistem bilgisi:             \u001B[1;32mtermux-info\u001B[0m\n\n" +
        " Topluluk & Destek: https://github.com/Furkan00487/modern-termux-advanced\n\n"

    val trSetupStorage = "#!/data/data/com.termux/files/usr/bin/bash\n\n" +
        "if [ \"${'$'}#\" != \"0\" ]; then\n" +
        "\techo 'kullanım: termux-setup-storage'\n" +
        "\techo 'Depolama izninin verildiğinden ve ${'$'}HOME/storage altında sembolik'\n" +
        "\techo 'bağlantıların hazır olduğundan emin olmak için argümansız çalıştırın'\n" +
        "\texit\n" +
        "fi\n\n" +
        "if [ -d \"/data/data/com.termux/files/home/storage\" ]; then\n" +
        "\tcat <<- EOF\n\n" +
        "\t'~/storage' dizini zaten mevcut görünüyor.\n" +
        "\tBu betik, yapısını sıfırdan yeniden oluşturacak ve\n" +
        "\tbağlantısı kopmuş tüm geçersiz dosyaları temizleyecektir.\n" +
        "\tGerçek depolama içeriğiniz KESİNLİKLE SİLİNMEYECEKTİR.\n\n" +
        "\tEOF\n" +
        "\tread -re -p \"Devam etmek istiyor musunuz? (e/h) \" CHOICE\n\n" +
        "\tif ! [[ \"${'$'}{CHOICE}\" =~ ^[eEyY] ]]; then\n" +
        "\t\techo \"Yapılandırma iptal edildi ve '~/storage' dizinine dokunulmadı.\"\n" +
        "\t\texit 1\n" +
        "\tfi\n" +
        "fi\n\n" +
        "case \"${'$'}{TERMUX__USER_ID:-}\" in ''|*[!0-9]*|0[0-9]*) TERMUX__USER_ID=0;; esac\n\n" +
        "am broadcast --user \"${'$'}TERMUX__USER_ID\" \\\n" +
        "\t-a \"com.termux.app.reload_style\" \\\n" +
        "\t--es \"com.termux.app.reload_style\" \"storage\" \\\n" +
        "\t \"com.termux\" > /dev/null\n"

    ZipFile(zipFile).use { zf ->
        ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile))).use { zos ->
            val entries = zf.entries()
            val buf = ByteArray(8192)
            var hasSetupMicrophone = false
            var hasTermuxX11 = false
            var hasTermuxX11Pref = false

            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val baos = ByteArrayOutputStream()
                zf.getInputStream(entry).use { input ->
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        baos.write(buf, 0, n)
                    }
                }
                var data = baos.toByteArray()

                if (!entry.isDirectory && entry.name.endsWith("etc/motd")) {
                    data = trMotd.toByteArray(StandardCharsets.UTF_8)
                } else if (!entry.isDirectory && entry.name.endsWith("bin/termux-setup-storage")) {
                    data = trSetupStorage.toByteArray(StandardCharsets.UTF_8)
                } else if (!entry.isDirectory && entry.name.endsWith("bin/termux-setup-microphone")) {
                    hasSetupMicrophone = true
                    data = trSetupMicrophone.toByteArray(StandardCharsets.UTF_8)
                } else if (!entry.isDirectory && entry.name.endsWith("bin/termux-x11")) {
                    hasTermuxX11 = true
                    data = termuxX11Script.toByteArray(StandardCharsets.UTF_8)
                } else if (!entry.isDirectory && entry.name.endsWith("bin/termux-x11-preference")) {
                    hasTermuxX11Pref = true
                    data = termuxX11PrefScript.toByteArray(StandardCharsets.UTF_8)
                }

                val newEntry = ZipEntry(entry.name)
                newEntry.time = entry.time
                zos.putNextEntry(newEntry)
                zos.write(data)
                zos.closeEntry()
            }

            if (!hasSetupMicrophone) {
                zos.putNextEntry(ZipEntry("bin/termux-setup-microphone"))
                zos.write(trSetupMicrophone.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            if (!hasTermuxX11) {
                zos.putNextEntry(ZipEntry("bin/termux-x11"))
                zos.write(termuxX11Script.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            if (!hasTermuxX11Pref) {
                zos.putNextEntry(ZipEntry("bin/termux-x11-preference"))
                zos.write(termuxX11PrefScript.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }

            // Bundle XKB keyboard layout data (share/X11/xkb) directly from build host (/usr/share/X11/xkb) so X11 works offline without external packages
            var hostXkbDir = File("/usr/share/X11/xkb")
            if (!hostXkbDir.exists()) {
                hostXkbDir = File("/data/data/com.termux/files/usr/share/X11/xkb")
            }
            if (hostXkbDir.exists() && hostXkbDir.isDirectory) {
                val assetsDir = File(appProjectDir, "src/main/assets")
                assetsDir.mkdirs()
                val xkbAssetZip = File(assetsDir, "xkb.zip")
                ZipOutputStream(BufferedOutputStream(FileOutputStream(xkbAssetZip))).use { xkbAssetZos ->
                    val basePath = hostXkbDir.absolutePath
                    val seenXkbEntries = HashSet<String>()
                    hostXkbDir.walkTopDown().filter { it.isFile }.forEach { f ->
                        val relSubPath = f.absolutePath.substring(basePath.length + 1).replace('\\', '/')
                        val zipEntryPath = "share/X11/xkb/$relSubPath"
                        if (seenXkbEntries.add(zipEntryPath)) {
                            val fbytes = f.readBytes()

                            zos.putNextEntry(ZipEntry(zipEntryPath))
                            zos.write(fbytes)
                            zos.closeEntry()

                            xkbAssetZos.putNextEntry(ZipEntry(zipEntryPath))
                            xkbAssetZos.write(fbytes)
                            xkbAssetZos.closeEntry()
                        }
                    }
                }
            } else {
                throw GradleException("Host XKB directory (/usr/share/X11/xkb) not found! Install xkb-data on the build host.")
            }
        }
    }

    zipFile.delete()
    if (!tempFile.renameTo(zipFile)) {
        throw GradleException("Failed to rename patched bootstrap zip file")
    }
    buildLogger.quiet("Patched bootstrap zip (${zipFile.name}) with custom Turkish MOTD banner, termux-setup-storage, termux-setup-microphone, termux-x11 and xkeyboard-config")
}

fun downloadBootstrap(appProjectDir: File, buildLogger: Logger, arch: String, expectedChecksum: String, version: String) {
    val localUrl = "src/main/cpp/bootstrap-$arch.zip"
    val file = File(appProjectDir, localUrl)
    val patchedMarker = File(appProjectDir, "src/main/cpp/bootstrap-$arch.patched3")
    if (file.exists() && patchedMarker.exists()) {
        return
    }

    val digest = MessageDigest.getInstance("SHA-256")
    if (file.exists()) {
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            while (true) {
                val readBytes = input.read(buffer)
                if (readBytes < 0) break
                digest.update(buffer, 0, readBytes)
            }
        }
        val checksum = BigInteger(1, digest.digest()).toString(16).padStart(64, '0')
        if (checksum == expectedChecksum) {
            patchBootstrapMotd(appProjectDir, buildLogger, file)
            patchedMarker.writeText("patched")
            return
        } else {
            buildLogger.quiet("Deleting old local file with wrong hash: $localUrl: expected: $expectedChecksum, actual: $checksum")
            file.delete()
            patchedMarker.delete()
        }
    }

    val remoteUrl = "https://github.com/termux/termux-packages/releases/download/bootstrap-$version/bootstrap-$arch.zip"
    buildLogger.quiet("Downloading $remoteUrl ...")

    file.parentFile.mkdirs()
    val connection = (URI(remoteUrl).toURL().openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
    }
    digest.reset()
    DigestInputStream(connection.getInputStream(), digest).use { digestStream ->
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            digestStream.copyTo(out)
        }
    }

    val checksum = BigInteger(1, digest.digest()).toString(16).padStart(64, '0')
    if (checksum != expectedChecksum) {
        file.delete()
        throw GradleException("Wrong checksum for $remoteUrl: expected: $expectedChecksum, actual: $checksum")
    }

    patchBootstrapMotd(appProjectDir, buildLogger, file)
    patchedMarker.writeText("patched")
}

val configuredPackageVariant = packageVariant
val appProjectDir = projectDir

tasks.named<Delete>("clean") {
    doLast {
        fileTree(File(appProjectDir, "src/main/cpp")) {
            include("bootstrap-*")
        }.forEach { it.delete() }
    }
}

val downloadBootstraps = tasks.register("downloadBootstraps") {
    val buildLogger = logger
    doLast {
        when (configuredPackageVariant) {
            "apt-android-7" -> {
                val version = "2026.02.12-r1%2Bapt.android-7"
                downloadBootstrap(appProjectDir, buildLogger, "aarch64", "ea2aeba8819e517db711f8c32369e89e7c52cee73e07930ff91185e1ab93f4f3", version)
                if (includeX64) {
                    downloadBootstrap(appProjectDir, buildLogger, "x86_64", "b7fd0f2e3a4de534be3144f9f91acc768630fc463eaf134ab2e64c545e834f7a", version)
                }
            }

            "apt-android-5" -> {
                val version = "2022.04.28-r6%2B$configuredPackageVariant"
                downloadBootstrap(appProjectDir, buildLogger, "aarch64", "913609d439415c828c5640be1b0561467e539cb1c7080662decaaca2fb4820e7", version)
            }

            else -> throw GradleException("Unsupported TERMUX_PACKAGE_VARIANT \"$configuredPackageVariant\"")
        }
    }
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
