package com.termux.app.activities

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import com.termux.R

@RunWith(RobolectricTestRunner::class)
class TermuxAppLinkActivityTest {

    @Test
    fun isAllowedAppLinkUriAcceptsOnlyHttpsOfficialHost() {
        assertTrue(TermuxAppLinkActivity.isAllowedAppLinkUri(Uri.parse("https://furkan00487.github.io/")))
        assertTrue(TermuxAppLinkActivity.isAllowedAppLinkUri(Uri.parse("HTTPS://FURKAN00487.GITHUB.IO/assets/logo.png")))

        assertFalse(TermuxAppLinkActivity.isAllowedAppLinkUri(null))
        assertFalse(TermuxAppLinkActivity.isAllowedAppLinkUri(Uri.parse("http://furkan00487.github.io/")))
        assertFalse(TermuxAppLinkActivity.isAllowedAppLinkUri(Uri.parse("https://user@furkan00487.github.io/")))
        assertFalse(TermuxAppLinkActivity.isAllowedAppLinkUri(Uri.parse("https://evil.furkan00487.github.io/")))
        assertFalse(TermuxAppLinkActivity.isAllowedAppLinkUri(Uri.parse("https://github.com/Furkan00487")))
    }

    @Test
    fun validAppLinkForwardsToWebViewerAndFinishesImmediately() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://furkan00487.github.io/?v=2"))
        val controller = Robolectric.buildActivity(TermuxAppLinkActivity::class.java, intent).setup()
        val activity = controller.get()

        assertTrue(activity.isFinishing)

        val next = Shadows.shadowOf(activity).nextStartedActivity
        assertNotNull(next)
        assertEquals(TermuxWebViewerActivity::class.java.name, next.component?.className)
        assertEquals("furkan00487.github.io", next.getStringExtra("com.termux.app.webviewer.EXTRA_TITLE"))
        assertEquals("https://furkan00487.github.io/?v=2", next.getStringExtra("com.termux.app.webviewer.EXTRA_URL"))
    }

    @Test
    fun disallowedAppLinkDoesNotLaunchWebViewerAndFinishesImmediately() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://furkan00487.github.io/"))
        val controller = Robolectric.buildActivity(TermuxAppLinkActivity::class.java, intent).setup()
        val activity = controller.get()

        assertTrue(activity.isFinishing)
        assertNull(Shadows.shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun manifestUsesTransparentThemeAndExcludesBridgeFromRecentsAndLauncher() {
        val context = RuntimeEnvironment.getApplication()
        val pm = context.packageManager
        val component = ComponentName(context, TermuxAppLinkActivity::class.java)
        val info = pm.getActivityInfo(component, 0)

        assertEquals(R.style.Theme_TermuxAppLink_Transparent, info.theme)
        assertTrue((info.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS) != 0)
        assertTrue((info.flags and ActivityInfo.FLAG_NO_HISTORY) != 0)
        assertTrue(info.exported)

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        val launcherNames = pm.queryIntentActivities(launcherIntent, 0).map { it.activityInfo.name }
        assertFalse(launcherNames.contains(TermuxAppLinkActivity::class.java.name))
    }
}
