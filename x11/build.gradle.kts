import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

apply(from = "version.gradle.kts")

val termuxX11VersionName = extra["termuxX11VersionName"] as String
val hostApplicationId = "com.termux"

android {
    namespace = "com.termux.x11"
    compileSdk {
        version = release(providers.gradleProperty("compileSdkVersion").get().toInt()) {
            minorApiLevel = providers.gradleProperty("compileSdkMinorVersion").get().toInt()
        }
    }
    ndkVersion = System.getenv("JITPACK_NDK_VERSION") ?: providers.gradleProperty("ndkVersion").get()

    defaultConfig {
        minSdk = providers.gradleProperty("minSdkVersion").get().toInt()
        buildConfigField("String", "VERSION_NAME", "\"$termuxX11VersionName\"")
        val commit = providers.exec {
            commandLine("git", "rev-parse", "HEAD")
            isIgnoreExitValue = true
        }.standardOutput.asText.get().trim().ifEmpty { System.getenv("CURRENT_COMMIT") ?: "NO_COMMIT" }
        buildConfigField("String", "COMMIT", "\"$commit\"")
        buildConfigField("String", "APPLICATION_ID", "\"$hostApplicationId\"")

        consumerProguardFiles("proguard-rules.pro")
        externalNativeBuild {
            cmake {
                abiFilters.add("arm64-v8a")
                if (System.getenv("TERMUX_BASELINE_PROFILE_X86_64") == "1") {
                    abiFilters.add("x86_64")
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }

    sourceSets {
        getByName("main") {
            java.directories.add("build/generated/java")
            res.directories.add("build/generated/templateRes")
        }
    }
}

val compileStubTask = tasks.register<JavaCompile>("compileStub") {
    source = fileTree("src/stub/java")
    classpath = files(androidComponents.sdkComponents.bootClasspath)
    destinationDirectory.set(layout.buildDirectory.dir("intermediates/stub_classes"))
    sourceCompatibility = JavaVersion.VERSION_1_8.toString()
    targetCompatibility = JavaVersion.VERSION_1_8.toString()
}

val jarStubTask = tasks.register<Jar>("jarStub") {
    dependsOn(compileStubTask)
    from(layout.buildDirectory.dir("intermediates/stub_classes"))
    archiveFileName.set("stub.jar")
    destinationDirectory.set(layout.buildDirectory.dir("intermediates/stub_jar"))
}

dependencies {
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    api(libs.androidx.preference)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core)
    implementation(libs.material)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    compileOnly(
        files(layout.buildDirectory.file("intermediates/stub_jar/stub.jar")) {
            builtBy(jarStubTask)
        },
    )
}

data class PrefEntry(
    val type: String,
    val key: String,
    val defaultValue: String,
    val entries: String = "",
    val values: String = "",
)

val generatePrefs = tasks.register("generatePrefs") {
    val prefsXmlFile = layout.projectDirectory.file("src/main/res/xml/preferences.xml")
    val outFile = layout.buildDirectory.file("generated/java/com/termux/x11/Prefs.java")
    inputs.file(prefsXmlFile)
    outputs.file(outFile)

    doLast {
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(prefsXmlFile.asFile)
        val preferenceNodes = doc.documentElement.getElementsByTagName("*")
        val preferences = mutableListOf<PrefEntry>()

        for (i in 0 until preferenceNodes.length) {
            val node = preferenceNodes.item(i) as? Element ?: continue
            when {
                node.nodeName == "EditTextPreference" && node.getAttribute("app:key") != "extra_keys_config" ->
                    preferences += PrefEntry("String", node.getAttribute("app:key"), node.getAttribute("app:defaultValue"))

                node.nodeName == "SeekBarPreference" ->
                    preferences += PrefEntry("Int", node.getAttribute("app:key"), node.getAttribute("app:defaultValue"))

                node.nodeName == "ListPreference" -> {
                    val entries = node.getAttribute("app:entries")
                    val values = node.getAttribute("app:entryValues")
                    preferences += PrefEntry(
                        type = "List",
                        key = node.getAttribute("app:key"),
                        defaultValue = node.getAttribute("app:defaultValue"),
                        entries = entries.substring(7),
                        values = values.substring(7),
                    )
                }

                node.nodeName == "SwitchPreferenceCompat" ->
                    preferences += PrefEntry("Boolean", node.getAttribute("app:key"), node.getAttribute("app:defaultValue"))
            }
        }

        val out = outFile.get().asFile
        out.parentFile.mkdirs()

        val sb = StringBuilder()
        sb.append("package com.termux.x11;\n")
        sb.append("import java.util.HashMap;\n")
        sb.append("import android.content.Context;\n")
        sb.append("import android.content.SharedPreferences;\n")
        sb.append("import com.termux.x11.utils.TermuxX11ExtraKeys;\n")
        sb.append("\n")
        sb.append("public class Prefs extends LoriePreferences.PrefsProto {\n")
        for (pref in preferences) {
            when (pref.type) {
                "Int", "Boolean" ->
                    sb.append("  public final ${pref.type}Preference ${pref.key} = new ${pref.type}Preference(\"${pref.key}\", ${pref.defaultValue});\n")

                "String" ->
                    sb.append("  public final StringPreference ${pref.key} = new StringPreference(\"${pref.key}\", \"${pref.defaultValue}\");\n")

                "List" ->
                    sb.append("  public final ${pref.type}Preference ${pref.key} = new ${pref.type}Preference(\"${pref.key}\", \"${pref.defaultValue}\", R.array.${pref.entries}, R.array.${pref.values});\n")
            }
        }
        sb.append("  public final StringPreference extra_keys_config = new StringPreference(\"extra_keys_config\", TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS);\n")
        sb.append("  public final HashMap<String, Preference> keys = new HashMap<>() {{\n")
        for (pref in preferences) {
            sb.append("    put(\"${pref.key}\", ${pref.key});\n")
        }
        sb.append("    put(\"extra_keys_config\", extra_keys_config);\n")
        sb.append("  }};\n")
        sb.append("\n")
        sb.append("  public Prefs() {}\n")
        sb.append("\n")
        sb.append("  @Override\n")
        sb.append("  public void attach(Context ctx, SharedPreferences preferences) {\n")
        sb.append("    super.attach(ctx, preferences);\n")
        sb.append("    Object legacyKeepScreenOn = preferences.getAll().get(\"keepScreenOn\");\n")
        sb.append("    if (legacyKeepScreenOn instanceof Boolean && !preferences.contains(\"screenIdleTimeout\"))\n")
        sb.append("      preferences.edit().putString(\"screenIdleTimeout\", (Boolean) legacyKeepScreenOn ? \"never\" : \"system\").commit();\n")
        sb.append("    Object legacyShowAdditionalKbd = preferences.getAll().get(\"showAdditionalKbd\");\n")
        sb.append("    if (legacyShowAdditionalKbd instanceof Boolean && !preferences.contains(\"additionalKbdMode\"))\n")
        sb.append("      preferences.edit().putString(\"additionalKbdMode\", (Boolean) legacyShowAdditionalKbd ? \"on\" : \"off\").commit();\n")
        sb.append("  }\n")
        sb.append("}\n")

        out.writeText(sb.toString())
    }
}

val generateShortcuts = tasks.register("generateShortcuts") {
    val templateFile = layout.projectDirectory.file("src/main/templates/xml/shortcuts.xml")
    val outFile = layout.buildDirectory.file("generated/templateRes/xml/lorie_shortcuts.xml")
    val appId = hostApplicationId
    inputs.file(templateFile)
    inputs.property("applicationId", appId)
    outputs.file(outFile)

    doLast {
        val out = outFile.get().asFile
        out.parentFile.mkdirs()
        out.writeText(templateFile.asFile.readText().replace("@@APPLICATION_ID@@", appId))
    }
}

afterEvaluate {
    tasks.named("preBuild") {
        dependsOn(generatePrefs, generateShortcuts)
    }
}
