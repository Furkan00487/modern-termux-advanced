plugins {
    `kotlin-dsl`
}

val securityOverrides = listOf(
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
    libs.guava.jre.get().toString(),
    libs.httpclient.get().toString(),
    libs.httpmime.get().toString(),
    libs.httpcore.get().toString(),
    libs.wire.runtime.asProvider().get().toString(),
    libs.wire.runtime.jvm.get().toString(),
)

configurations.all {
    resolutionStrategy {
        force(*securityOverrides.toTypedArray())
    }
}

dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.kotlin.gradle.plugin)

    // Pin patched transitive dependencies on the build classpath from libs.versions.toml
    securityOverrides.forEach { coord ->
        implementation(coord)
    }
}
