package com.termux.app;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.widget.Toast;

import com.termux.api.TermuxApiReceiver;
import com.termux.api.apis.ToastAPI;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.P, application = Application.class)
public class ToastApiTest {

    @Before
    public void setUp() {
        ShadowToast.reset();
    }

    @Test
    public void toastApiAndReceiverClassesArePresent() {
        assertNotNull(TermuxApiReceiver.class);
        assertNotNull(ToastAPI.class);
    }

    @Test
    public void toastScriptUsesModernApiHelperAndSupportsOptions() {
        String script = TermuxInstaller.getTermuxToastScriptContent();
        assertTrue(script.startsWith("#!/data/data/com.termux/files/usr/bin/bash\n"));
        assertTrue(script.contains("Modern Termux"));
        assertTrue(script.contains("SCRIPTNAME=termux-toast"));
        assertTrue(script.contains("libexec/modern-termux-api\" Toast"));
        assertTrue(script.contains("while getopts :hsc:b:g: option"));
        assertTrue(script.contains("read -t 3 -r -d '' TOAST_TEXT"));
    }

    @Test
    public void colorExtraParsesValidColorsAndFallsBackOnInvalidInput() {
        Intent intent = new Intent();
        assertEquals(Color.GRAY, ToastAPI.getColorExtra(intent, "background", Color.GRAY));

        intent.putExtra("background", "red");
        assertEquals(Color.RED, ToastAPI.getColorExtra(intent, "background", Color.GRAY));

        intent.putExtra("text_color", "#00E5FF");
        assertEquals(Color.parseColor("#00E5FF"), ToastAPI.getColorExtra(intent, "text_color", Color.WHITE));

        intent.putExtra("background", "not-a-color");
        assertEquals(Color.GRAY, ToastAPI.getColorExtra(intent, "background", Color.GRAY));
    }

    @Test
    public void gravityExtraMapsSupportedPositionsAndDefaultsToCenter() {
        Intent intent = new Intent();
        assertEquals(Gravity.CENTER, ToastAPI.getGravityExtra(intent));

        intent.putExtra("gravity", "top");
        assertEquals(Gravity.TOP, ToastAPI.getGravityExtra(intent));

        intent.putExtra("gravity", "middle");
        assertEquals(Gravity.CENTER, ToastAPI.getGravityExtra(intent));

        intent.putExtra("gravity", "bottom");
        assertEquals(Gravity.BOTTOM, ToastAPI.getGravityExtra(intent));

        intent.putExtra("gravity", "unknown");
        assertEquals(Gravity.CENTER, ToastAPI.getGravityExtra(intent));
    }

    @Test
    public void showToastSkipsEmptyTextAndShowsOnPreR() {
        Context context = RuntimeEnvironment.getApplication();

        ToastAPI.showToast(context, "", Toast.LENGTH_SHORT, Color.GRAY, Color.WHITE, Gravity.CENTER);
        assertEquals(0, ShadowToast.shownToastCount());
        assertNull(ShadowToast.getLatestToast());

        ToastAPI.showToast(context, "Merhaba Termux", Toast.LENGTH_SHORT, Color.BLACK, Color.CYAN, Gravity.TOP);
        assertEquals(1, ShadowToast.shownToastCount());
        assertEquals("Merhaba Termux", ShadowToast.getTextOfLatestToast());
    }

    @Test
    @Config(sdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE, application = Application.class)
    public void showToastWorksWithoutDeprecatedViewOnAndroid11Plus() {
        Context context = RuntimeEnvironment.getApplication();

        ToastAPI.showToast(context, "Android 14 Toast", Toast.LENGTH_LONG, Color.RED, Color.WHITE, Gravity.BOTTOM);
        assertEquals(1, ShadowToast.shownToastCount());
        assertEquals("Android 14 Toast", ShadowToast.getTextOfLatestToast());
    }
}
