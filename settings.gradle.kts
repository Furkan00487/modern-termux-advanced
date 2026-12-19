pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

include(":app", ":termux-shared", ":terminal-emulator", ":terminal-view", ":x11", ":baselineprofile")
