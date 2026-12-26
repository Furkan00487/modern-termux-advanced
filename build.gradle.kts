import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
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
    libs.xz.get().toString(),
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
        options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked", "-Werror"))
    }
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(true)
    }
}

tasks.named<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
