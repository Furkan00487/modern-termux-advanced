import com.android.build.api.dsl.CommonExtension

extensions.configure<CommonExtension> {
    compileSdk {
        version = release(providers.gradleProperty("compileSdkVersion").get().toInt()) {
            minorApiLevel = providers.gradleProperty("compileSdkMinorVersion").get().toInt()
        }
    }
}
