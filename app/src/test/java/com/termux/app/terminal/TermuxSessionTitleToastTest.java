package com.termux.app.terminal;

import static org.junit.Assert.assertEquals;

import android.app.Application;

import com.termux.app.TermuxActivity;
import com.termux.terminal.TerminalSession;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowToast;

import java.lang.reflect.Field;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28}, application = Application.class)
public class TermuxSessionTitleToastTest {

    @Test
    public void onTitleChangedForNonCurrentSessionDoesNotShowToast() throws Exception {
        TermuxActivity activity = Robolectric.buildActivity(TermuxActivity.class).get();
        Field visibleField = TermuxActivity.class.getDeclaredField("mIsVisible");
        visibleField.setAccessible(true);
        visibleField.setBoolean(activity, true);

        TermuxTerminalSessionActivityClient client = new TermuxTerminalSessionActivityClient(activity);
        TerminalSession backgroundSession = new TerminalSession(
            "/system/bin/sh",
            "/",
            new String[0],
            new String[0],
            1000,
            client
        );
        backgroundSession.mSessionName = "bg-worker";

        ShadowToast.reset();
        client.onTitleChanged(backgroundSession);

        assertEquals(0, ShadowToast.shownToastCount());
    }
}
