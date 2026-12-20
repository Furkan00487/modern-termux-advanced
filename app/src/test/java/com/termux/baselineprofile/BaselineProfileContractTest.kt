package com.termux.baselineprofile

import com.termux.app.activities.SettingsActivity
import com.termux.shared.termux.TermuxConstants
import com.termux.x11.X11PreferenceBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies that literal identifiers duplicated in `:baselineprofile` stay aligned with `:app` and `:x11`,
 * since AGP prohibits `com.android.test` modules from depending on their target application module.
 */
class BaselineProfileContractTest {

    @Test
    fun generatorConstantsMatchAppContracts() {
        val generator = resolveRepoFile(
            "baselineprofile/src/main/java/com/termux/baselineprofile/BaselineProfileGenerator.kt",
        ).readText()
        val constants = parseStringConstants(generator)

        assertEquals(TermuxConstants.TERMUX_PACKAGE_NAME, constants["PACKAGE_NAME"])
        assertEquals(SettingsActivity::class.java.name, constants["SETTINGS_ACTIVITY"])
        assertEquals(X11PreferenceBridge.EXTRA_INITIAL_SECTION, constants["EXTRA_INITIAL_SECTION"])
        assertEquals(X11PreferenceBridge.EXTRA_INITIAL_SUBSCREEN, constants["EXTRA_INITIAL_SUBSCREEN"])
        assertEquals(X11PreferenceBridge.SECTION_X11, constants["SECTION_X11"])

        val subscreenAbout = constants["SUBSCREEN_ABOUT"]
        val navHostSource = resolveRepoFile(
            "app/src/main/java/com/termux/app/settings/navigation/SettingsNavHost.kt",
        ).readText()
        assertTrue(
            "Expected SettingsNavHost to route subscreen \"$subscreenAbout\"",
            subscreenAbout != null && navHostSource.contains("launchTarget.subscreen == \"$subscreenAbout\""),
        )

        val layoutXml = resolveRepoFile("app/src/main/res/layout/activity_termux.xml").readText()
        assertTrue(
            "Expected drawer layout id in activity_termux.xml",
            layoutXml.contains("android:id=\"@+id/${constants["DRAWER_LAYOUT_ID"]}\""),
        )
        assertTrue(
            "Expected drawer content id in activity_termux.xml",
            layoutXml.contains("android:id=\"@+id/${constants["DRAWER_CONTENT_ID"]}\""),
        )
    }

    private fun parseStringConstants(source: String): Map<String, String> {
        val regex = Regex("""const\s+val\s+(\w+)\s*=\s*"([^"]+)"""")
        return regex.findAll(source).associate { match ->
            match.groupValues[1] to match.groupValues[2]
        }
    }

    private fun resolveRepoFile(relativePath: String): File {
        val fromAppModule = File("../$relativePath")
        if (fromAppModule.isFile) return fromAppModule
        val fromRoot = File(relativePath)
        check(fromRoot.isFile) { "Could not locate $relativePath from ${File(".").absolutePath}" }
        return fromRoot
    }
}
