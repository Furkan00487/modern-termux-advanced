buildscript {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
    dependencies {
        // Keep in sync with gradle/libs.versions.toml (buildscript cannot access version catalog accessors)
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
        classpath("org.bouncycastle:bcprov-jdk18on:1.87")
        classpath("org.bouncycastle:bcpkix-jdk18on:1.87")
        classpath("io.netty:netty-codec-http2:4.2.22.Final")
        classpath("io.netty:netty-handler:4.2.22.Final")
        classpath("io.netty:netty-handler-proxy:4.2.22.Final")
        classpath("org.bitbucket.b_c:jose4j:0.9.7")
        classpath("org.jdom:jdom2:2.0.6.1")
        classpath("com.google.protobuf:protobuf-java:4.37.0")
        classpath("com.google.protobuf:protobuf-kotlin:4.37.0")
        classpath("org.apache.commons:commons-compress:1.28.0")
        classpath("org.apache.commons:commons-lang3:3.22.0")
        classpath("org.tukaani:xz:1.13")
        classpath("com.google.guava:guava:33.8.0-jre")
        classpath("org.apache.httpcomponents:httpclient:4.5.14")
        classpath("org.apache.httpcomponents:httpmime:4.5.14")
        classpath("org.apache.httpcomponents:httpcore:4.4.16")
    }
    configurations.all {
        resolutionStrategy {
            force(
                "org.bouncycastle:bcprov-jdk18on:1.87",
                "org.bouncycastle:bcpkix-jdk18on:1.87",
                "io.netty:netty-codec:4.2.22.Final",
                "io.netty:netty-codec-http:4.2.22.Final",
                "io.netty:netty-codec-http2:4.2.22.Final",
                "io.netty:netty-handler:4.2.22.Final",
                "io.netty:netty-handler-proxy:4.2.22.Final",
                "org.bitbucket.b_c:jose4j:0.9.7",
                "org.jdom:jdom2:2.0.6.1",
                "com.google.protobuf:protobuf-java:4.37.0",
                "com.google.protobuf:protobuf-kotlin:4.37.0",
                "org.apache.commons:commons-compress:1.28.0",
                "org.apache.commons:commons-lang3:3.22.0",
                "com.google.guava:guava:33.8.0-jre",
                "org.apache.httpcomponents:httpclient:4.5.14",
                "org.apache.httpcomponents:httpmime:4.5.14",
                "org.apache.httpcomponents:httpcore:4.4.16",
            )
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.androidx.baselineprofile) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**/*.kt", "**/.gradle/**/*.kt")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(
            mapOf(
                "ktlint_standard_no-wildcard-imports" to "disabled",
                "ktlint_standard_function-naming" to "disabled",
                "ktlint_standard_filename" to "disabled",
            ),
        )
    }
    kotlinGradle {
        target("**/*.kts")
        targetExclude("**/build/**/*.kts", "**/.gradle/**/*.kts")
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(
            mapOf(
                "ktlint_standard_max-line-length" to "disabled",
            ),
        )
    }
}

val forcedProjectDeps = listOf(
    libs.bouncycastle.bcprov.get().toString(),
    libs.bouncycastle.bcpkix.get().toString(),
    libs.netty.codec.asProvider().get().toString(),
    libs.netty.codec.http.get().toString(),
    libs.netty.codec.http2.get().toString(),
    libs.netty.handler.asProvider().get().toString(),
    libs.netty.handler.proxy.get().toString(),
    libs.jose4j.get().toString(),
    libs.jdom2.get().toString(),
    libs.protobuf.java.get().toString(),
    libs.protobuf.kotlin.get().toString(),
    libs.commons.compress.get().toString(),
    libs.commons.lang3.get().toString(),
    libs.guava.android.get().toString(),
    libs.httpclient.get().toString(),
    libs.httpmime.get().toString(),
    libs.httpcore.get().toString(),
    libs.wire.runtime.asProvider().get().toString(),
    libs.wire.runtime.jvm.get().toString(),
)

allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
    configurations.all {
        resolutionStrategy {
            force(*forcedProjectDeps.toTypedArray())
        }
    }
    tasks.withType<JavaCompile>().configureEach {
        options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
    }
}

tasks.named<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
