package com.termux.app.settings

import android.content.Context
import com.termux.app.settings.data.ResolutionUpdateResult
import com.termux.app.settings.data.X11SettingsRepository
import com.termux.app.settings.data.X11SettingsRules
import com.termux.app.settings.data.X11SettingsUiState
import com.termux.x11.LorieApp
import com.termux.x11.MainActivity
import com.termux.x11.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class X11SettingsRulesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences(LorieApp.X11_PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun displayScaleSnapsToMultiplesOfTen() {
        assertEquals(130, X11SettingsRules.snapDisplayScale(134))
        assertEquals(140, X11SettingsRules.snapDisplayScale(136))
        assertEquals(30, X11SettingsRules.snapDisplayScale(5))
        assertEquals(300, X11SettingsRules.snapDisplayScale(400))

        val repo = X11SettingsRepository(context)
        val saved = repo.setDisplayScale(143)
        assertEquals(140, saved)
        assertEquals(140, repo.state.value.displayScale)
    }

    @Test
    fun customResolutionRejectsInvalidFormatsAndPreservesExisting() {
        val repo = X11SettingsRepository(context)
        assertEquals(ResolutionUpdateResult.Saved, repo.setCustomResolution("1920x1080"))
        assertEquals("1920x1080", repo.state.value.displayResolutionCustom)

        assertEquals(ResolutionUpdateResult.InvalidFormat, repo.setCustomResolution(""))
        assertEquals(ResolutionUpdateResult.InvalidFormat, repo.setCustomResolution("1280"))
        assertEquals(ResolutionUpdateResult.InvalidFormat, repo.setCustomResolution("0x720"))
        assertEquals(ResolutionUpdateResult.InvalidFormat, repo.setCustomResolution("-1920x1080"))
        assertEquals(ResolutionUpdateResult.InvalidFormat, repo.setCustomResolution("abcxdef"))
        assertEquals("1920x1080", repo.state.value.displayResolutionCustom)
    }

    @Test
    fun pauseEscRuleFollowsDexMetaKeyCapture() {
        val repo = X11SettingsRepository(context)
        assertFalse(repo.state.value.dexMetaKeyCapture)
        assertFalse(repo.state.value.isPauseEscEnabled)

        assertFalse(X11SettingsRules.isPauseEscEnabled(dexMetaKeyCapture = false))
        assertTrue(X11SettingsRules.isPauseEscEnabled(dexMetaKeyCapture = true))
        assertFalse(X11SettingsUiState().isPauseEscEnabled)
        assertTrue(X11SettingsUiState(dexMetaKeyCapture = true).isPauseEscEnabled)

        repo.setBoolean("dexMetaKeyCapture", true)
        assertTrue(repo.state.value.dexMetaKeyCapture)
        assertTrue(repo.state.value.isPauseEscEnabled)

        repo.setBoolean("dexMetaKeyCapture", false)
        assertFalse(repo.state.value.dexMetaKeyCapture)
        assertFalse(repo.state.value.isPauseEscEnabled)
    }

    @Test
    fun selectingOnModeForcesAdditionalKbdVisibleAndMigratesLegacyBoolean() {
        val repo = X11SettingsRepository(context)
        assertEquals("on", repo.state.value.additionalKbdMode)

        repo.setBoolean("additionalKbdVisible", false)
        assertFalse(repo.state.value.additionalKbdVisible)

        repo.setListOrString("additionalKbdMode", "floating")
        assertEquals("floating", repo.state.value.additionalKbdMode)
        assertEquals("Floating keyboard button only", repo.state.value.labelForChoice("additionalKbdMode", "floating"))

        repo.setListOrString("additionalKbdMode", "on")
        assertEquals("on", repo.state.value.additionalKbdMode)
        assertTrue(repo.state.value.additionalKbdVisible)

        val sp = context.getSharedPreferences(LorieApp.X11_PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().clear().putBoolean("showAdditionalKbd", false).commit()
        Prefs().attach(context, sp)
        assertEquals("off", X11SettingsRepository(context).state.value.additionalKbdMode)

        sp.edit().clear().putBoolean("showAdditionalKbd", true).commit()
        Prefs().attach(context, sp)
        assertEquals("on", X11SettingsRepository(context).state.value.additionalKbdMode)
    }

    @Test
    fun bellBehaviourDefaultsToOffAndUpdatesChoiceLabel() {
        val repo = X11SettingsRepository(context)
        assertEquals("off", repo.state.value.bellBehaviour)
        assertEquals("Off", repo.state.value.labelForChoice("bellBehaviour", "off"))

        repo.setListOrString("bellBehaviour", "vibrate")
        assertEquals("vibrate", repo.state.value.bellBehaviour)
        assertEquals("Vibrate", repo.state.value.labelForChoice("bellBehaviour", "vibrate"))

        repo.setListOrString("bellBehaviour", "beep")
        assertEquals("beep", repo.state.value.bellBehaviour)
        assertEquals("Beep", repo.state.value.labelForChoice("bellBehaviour", "beep"))
    }

    @Test
    fun screenIdleTimeoutConflictDetection() {
        assertFalse(X11SettingsRules.hasScreenIdleTimeoutConflict("never", 600_000L))
        assertFalse(X11SettingsRules.hasScreenIdleTimeoutConflict("system", 600_000L))
        assertFalse(X11SettingsRules.hasScreenIdleTimeoutConflict("10", 60_000L))
        assertTrue(X11SettingsRules.hasScreenIdleTimeoutConflict("5", 600_000L))
    }

    @Test
    fun dependencyVisibilityAndEnablementRules() {
        assertFalse(X11SettingsRules.isDisplayScaleVisible("native"))
        assertTrue(X11SettingsRules.isDisplayScaleVisible("scaled"))
        assertTrue(X11SettingsRules.isDisplayStretchEnabled("exact"))
        assertTrue(X11SettingsRules.isDisplayStretchEnabled("custom"))
        assertFalse(X11SettingsRules.isDisplayStretchEnabled("scaled"))
        assertFalse(X11SettingsRules.isScaleTouchpadEnabled("1", "native"))
        assertTrue(X11SettingsRules.isScaleTouchpadEnabled("1", "scaled"))
        assertFalse(X11SettingsRules.isScaleTouchpadEnabled("2", "scaled"))
    }

    @Test
    fun floatingKeyboardPositionRatiosClampAndRestoreProportionally() {
        val ratioX = MainActivity.computeNormalizedRatio(540f, 0f, 1080f)
        val ratioY = MainActivity.computeNormalizedRatio(1800f, 0f, 2000f)
        assertEquals(0.5f, ratioX, 0.0001f)
        assertEquals(0.9f, ratioY, 0.0001f)

        assertEquals(1.0f, MainActivity.computeNormalizedRatio(2500f, 0f, 1000f), 0.0001f)
        assertEquals(0.0f, MainActivity.computeNormalizedRatio(-50f, 0f, 1000f), 0.0001f)
        assertEquals(0.0f, MainActivity.computeNormalizedRatio(100f, 50f, 50f), 0.0001f)

        assertEquals(1000f, MainActivity.resolveCoordinateFromRatio(ratioX, 0f, 2000f), 0.0001f)
        assertEquals(900f, MainActivity.resolveCoordinateFromRatio(ratioY, 0f, 1000f), 0.0001f)
    }

    @Test
    fun floatingKeyboardDragIgnoresStaleSavedRatiosAndClampsCurrentCoordinates() {
        val whileDragging = MainActivity.resolveFloatingKeyboardPosition(
            /* dragging = */
            true,
            /* currentX = */
            448f,
            /* currentY = */
            1252f,
            /* ratioX = */
            0.8f,
            /* ratioY = */
            0.35f,
            /* minX = */
            0f,
            /* maxX = */
            936f,
            /* minY = */
            0f,
            /* restMaxY = */
            2000f,
            /* clampMaxY = */
            1400f,
        )
        assertEquals(448f, whileDragging.x, 0.0001f)
        assertEquals(1252f, whileDragging.y, 0.0001f)

        val clampedWhileDragging = MainActivity.resolveFloatingKeyboardPosition(
            /* dragging = */
            true,
            /* currentX = */
            1200f,
            /* currentY = */
            -20f,
            /* ratioX = */
            0.5f,
            /* ratioY = */
            0.5f,
            /* minX = */
            0f,
            /* maxX = */
            936f,
            /* minY = */
            0f,
            /* restMaxY = */
            2000f,
            /* clampMaxY = */
            1400f,
        )
        assertEquals(936f, clampedWhileDragging.x, 0.0001f)
        assertEquals(0f, clampedWhileDragging.y, 0.0001f)

        val restoredWhenIdle = MainActivity.resolveFloatingKeyboardPosition(
            /* dragging = */
            false,
            /* currentX = */
            448f,
            /* currentY = */
            1252f,
            /* ratioX = */
            0.5f,
            /* ratioY = */
            0.5f,
            /* minX = */
            0f,
            /* maxX = */
            1000f,
            /* minY = */
            0f,
            /* restMaxY = */
            2000f,
            /* clampMaxY = */
            1400f,
        )
        assertEquals(500f, restoredWhenIdle.x, 0.0001f)
        assertEquals(1000f, restoredWhenIdle.y, 0.0001f)
    }

    @Test
    fun floatingPositionAndToolbarVisibilitySkipFullX11PreferenceReload() {
        assertTrue(MainActivity.shouldSkipPreferenceReload("additionalKbdVisible"))
        assertTrue(MainActivity.shouldSkipPreferenceReload("floatingKeyboardPosXRatio"))
        assertTrue(MainActivity.shouldSkipPreferenceReload("floatingKeyboardPosYRatio"))
        assertFalse(MainActivity.shouldSkipPreferenceReload("fullscreen"))
        assertFalse(MainActivity.shouldSkipPreferenceReload("additionalKbdMode"))
    }

    @Test
    fun fullscreenDefaultsToEnabledWhileHideCutoutRemainsDisabled() {
        val repo = X11SettingsRepository(context)
        assertTrue(repo.state.value.fullscreen)
        assertFalse(repo.state.value.hideCutout)

        val sp = context.getSharedPreferences(LorieApp.X11_PREFS_NAME, Context.MODE_PRIVATE)
        val prefs = Prefs().apply { attach(context, sp) }
        assertTrue(prefs.fullscreen.get())
        assertFalse(prefs.hideCutout.get())
    }

    @Test
    fun lockedSwitchesShowEffectiveStateWithoutOverwritingStoredValues() {
        val state = X11SettingsUiState(
            displayResolutionMode = "native",
            adjustResolution = true,
            displayStretch = true,
            touchMode = "2",
            scaleTouchpad = true,
            showMouseHelper = true,
            dexMetaKeyCapture = false,
            pauseKeyInterceptingWithEsc = true,
            hideEKBarWithoutIme = true,
            adjustHeightForEK = false,
        )

        assertFalse(state.isDisplayStretchEnabled)
        assertFalse(state.effectiveAdjustResolution)
        assertFalse(state.effectiveDisplayStretch)
        assertTrue(state.adjustResolution)
        assertTrue(state.displayStretch)

        assertFalse(state.isScaleTouchpadEnabled)
        assertFalse(state.effectiveScaleTouchpad)
        assertTrue(state.scaleTouchpad)

        assertFalse(state.isMouseHelperEnabled)
        assertFalse(state.effectiveShowMouseHelper)
        assertTrue(state.showMouseHelper)

        assertFalse(state.isPauseEscEnabled)
        assertFalse(state.effectivePauseKeyInterceptingWithEsc)
        assertTrue(state.pauseKeyInterceptingWithEsc)

        assertFalse(state.isAdjustHeightForEkEnabled)
        assertTrue(state.effectiveAdjustHeightForEK)
        assertFalse(state.adjustHeightForEK)

        val repo = X11SettingsRepository(context)
        repo.setBoolean("adjustHeightForEK", false)
        repo.setBoolean("hideEKBarWithoutIme", true)
        assertFalse(repo.state.value.adjustHeightForEK)
        assertFalse(repo.state.value.isAdjustHeightForEkEnabled)
        assertTrue(repo.state.value.effectiveAdjustHeightForEK)
    }
}
