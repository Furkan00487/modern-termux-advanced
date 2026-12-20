package com.termux.baselineprofile

import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generateStartup() {
        rule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
        }
    }

    @Test
    fun generateUserJourneys() {
        rule.collect(
            packageName = PACKAGE_NAME,
            includeInStartupProfile = false,
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()

            val width = device.displayWidth
            val height = device.displayHeight
            val centerX = width / 2

            // Open and dismiss the Compose navigation drawer using dynamic bounds.
            openAndDismissDrawer()

            // Termux Settings root list (Compose M3 Expressive + Navigation3).
            startActivityAndWait(settingsIntent())
            device.waitForIdle()
            device.swipe(centerX, (height * 0.78f).toInt(), centerX, (height * 0.25f).toInt(), 20)
            device.waitForIdle()
            device.swipe(centerX, (height * 0.30f).toInt(), centerX, (height * 0.80f).toInt(), 20)
            device.waitForIdle()

            // About screen.
            startActivityAndWait(
                settingsIntent().putExtra(EXTRA_INITIAL_SUBSCREEN, SUBSCREEN_ABOUT),
            )
            device.waitForIdle()
            device.swipe(centerX, (height * 0.78f).toInt(), centerX, (height * 0.25f).toInt(), 20)
            device.waitForIdle()
            device.swipe(centerX, (height * 0.30f).toInt(), centerX, (height * 0.80f).toInt(), 20)
            device.waitForIdle()

            // X11 Settings section.
            startActivityAndWait(
                settingsIntent().putExtra(EXTRA_INITIAL_SECTION, SECTION_X11),
            )
            device.waitForIdle()
            device.swipe(centerX, (height * 0.78f).toInt(), centerX, (height * 0.25f).toInt(), 20)
            device.waitForIdle()
            device.pressBack()
            device.waitForIdle()
        }
    }

    private fun MacrobenchmarkScope.openAndDismissDrawer() {
        val bounds = device.findObject(By.res(PACKAGE_NAME, DRAWER_LAYOUT_ID))?.visibleBounds
            ?: Rect(0, 0, device.displayWidth, device.displayHeight)
        val startX = bounds.left + (bounds.width() * 0.01f).toInt().coerceAtLeast(1)
        val endX = bounds.left + (bounds.width() * 0.72f).toInt()
        val swipeY = bounds.top + (bounds.height() * 0.35f).toInt()

        device.swipe(startX, swipeY, endX, swipeY, 15)
        if (device.wait(Until.hasObject(By.res(PACKAGE_NAME, DRAWER_CONTENT_ID)), DRAWER_WAIT_TIMEOUT_MS)) {
            device.waitForIdle()
            device.pressBack()
            device.waitForIdle()
        }
    }

    private fun settingsIntent(): Intent = Intent().apply {
        component = ComponentName(PACKAGE_NAME, SETTINGS_ACTIVITY)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    private companion object {
        const val PACKAGE_NAME = "com.termux"
        const val SETTINGS_ACTIVITY = "com.termux.app.activities.SettingsActivity"
        const val EXTRA_INITIAL_SECTION = "extra_initial_section"
        const val EXTRA_INITIAL_SUBSCREEN = "extra_initial_subscreen"
        const val SECTION_X11 = "x11"
        const val SUBSCREEN_ABOUT = "about"
        const val DRAWER_LAYOUT_ID = "drawer_layout"
        const val DRAWER_CONTENT_ID = "left_drawer_compose_view"
        const val DRAWER_WAIT_TIMEOUT_MS = 1_500L
    }
}
