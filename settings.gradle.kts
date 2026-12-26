pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

include(":app", ":termux-shared", ":terminal-emulator", ":terminal-view", ":ui-theme", ":x11", ":baselineprofile")
