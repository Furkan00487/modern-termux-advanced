package com.termux.app;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.termux.R;
import com.termux.api.TermuxApiReceiver;
import com.termux.api.apis.NotificationAPI;
import com.termux.api.util.PendingIntentUtils;
import com.termux.api.util.ResultReturner;
import com.termux.shared.termux.TermuxConstants;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowPendingIntent;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.P, application = Application.class)
public class NotificationApiTest {

    private Context context;
    private NotificationManager notificationManager;
    private ShadowNotificationManager shadowNotificationManager;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        shadowNotificationManager = Shadows.shadowOf(notificationManager);
        notificationManager.cancelAll();
        shadowNotificationManager.setNotificationsEnabled(true);
    }

    @Test
    public void notificationApiAndUtilClassesArePresent() {
        assertNotNull(TermuxApiReceiver.class);
        assertNotNull(NotificationAPI.class);
        assertNotNull(PendingIntentUtils.class);
    }

    @Test
    public void managedNotificationScriptsUseModernApiHelper() {
        String notifyScript = TermuxInstaller.getTermuxNotificationScriptContent();
        assertTrue(notifyScript.startsWith("#!/data/data/com.termux/files/usr/bin/bash\n"));
        assertTrue(notifyScript.contains("Modern Termux"));
        assertTrue(notifyScript.contains("SCRIPTNAME=termux-notification"));
        assertTrue(notifyScript.contains("libexec/modern-termux-api\" Notification"));
        assertTrue(notifyScript.contains("  --vibrate pattern"));
        assertTrue(notifyScript.contains("--type"));
        assertTrue(notifyScript.contains("--media-previous"));

        String removeScript = TermuxInstaller.getTermuxNotificationRemoveScriptContent();
        assertTrue(removeScript.startsWith("#!/data/data/com.termux/files/usr/bin/sh\n"));
        assertTrue(removeScript.contains("Modern Termux"));
        assertTrue(removeScript.contains("libexec/modern-termux-api\" NotificationRemove --es id \"$1\""));

        String channelScript = TermuxInstaller.getTermuxNotificationChannelScriptContent();
        assertTrue(channelScript.startsWith("#!/data/data/com.termux/files/usr/bin/bash\n"));
        assertTrue(channelScript.contains("Modern Termux"));
        assertTrue(channelScript.contains("libexec/modern-termux-api\" NotificationChannel --es id \"$1\" --es name \"$2\""));
    }

    @Test
    public void iconResolverMapsSupportedIconsAndFallsBackToEventNote() {
        assertEquals(R.drawable.ic_info_black_24dp, NotificationAPI.resolveSmallIconResId("info"));
        assertEquals(R.drawable.ic_warning_black_24dp, NotificationAPI.resolveSmallIconResId("warning"));
        assertEquals(R.drawable.ic_error_black_24dp, NotificationAPI.resolveSmallIconResId("error"));
        assertEquals(R.drawable.ic_check_circle_black_24dp, NotificationAPI.resolveSmallIconResId("check_circle"));
        assertEquals(R.drawable.ic_done_black_24dp, NotificationAPI.resolveSmallIconResId("done"));
        assertEquals(R.drawable.ic_file_download_black_24dp, NotificationAPI.resolveSmallIconResId("file_download"));
        assertEquals(R.drawable.ic_notifications_black_24dp, NotificationAPI.resolveSmallIconResId("notifications"));
        assertEquals(R.drawable.ic_alarm_black_24dp, NotificationAPI.resolveSmallIconResId("alarm"));
        assertEquals(R.drawable.ic_build_black_24dp, NotificationAPI.resolveSmallIconResId("build"));
        assertEquals(R.drawable.ic_event_note_black_24dp, NotificationAPI.resolveSmallIconResId(null));
        assertEquals(R.drawable.ic_event_note_black_24dp, NotificationAPI.resolveSmallIconResId("nonexistent_icon"));
    }

    @Test
    public void postsDefaultCategoryNotificationAndSupportsRemove() {
        Intent intent = new Intent();
        intent.putExtra("id", "build-done");
        intent.putExtra("title", "Build Finished");
        intent.putExtra("icon", "check_circle");

        StringWriter sw = new StringWriter();
        boolean posted = NotificationAPI.postNotification(context, intent, "APK compiled successfully", new PrintWriter(sw));
        assertTrue(posted);
        assertEquals("", sw.toString());

        NotificationChannel defaultChannel = notificationManager.getNotificationChannel(NotificationAPI.DEFAULT_CHANNEL_ID);
        assertNotNull(defaultChannel);
        assertEquals(NotificationAPI.DEFAULT_CHANNEL_NAME, defaultChannel.getName().toString());

        Notification postedNotification = shadowNotificationManager.getNotification("build-done", 0);
        assertNotNull(postedNotification);
        assertEquals("Build Finished", postedNotification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE));
        assertEquals("APK compiled successfully", postedNotification.extras.getCharSequence(NotificationCompat.EXTRA_TEXT));

        notificationManager.cancel("build-done", 0);
        assertNull(shadowNotificationManager.getNotification("build-done", 0));
    }

    @Test
    public void blocksNotificationWhenDefaultCategoryIsDisabled() {
        NotificationChannel disabledDefault = new NotificationChannel(
            NotificationAPI.DEFAULT_CHANNEL_ID,
            NotificationAPI.DEFAULT_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_NONE);
        notificationManager.createNotificationChannel(disabledDefault);

        Intent intent = new Intent();
        intent.putExtra("id", "blocked-test");
        intent.putExtra("title", "Should Not Post");

        StringWriter sw = new StringWriter();
        boolean posted = NotificationAPI.postNotification(context, intent, "Hidden", new PrintWriter(sw));
        assertFalse(posted);
        assertTrue(sw.toString().contains(NotificationAPI.DEFAULT_CHANNEL_NAME));
        assertNull(shadowNotificationManager.getNotification("blocked-test", 0));
    }

    @Test
    public void blocksNotificationWhenAppNotificationsAreDisabled() {
        shadowNotificationManager.setNotificationsEnabled(false);

        Intent intent = new Intent();
        intent.putExtra("id", "app-disabled-test");
        intent.putExtra("title", "Blocked");

        StringWriter sw = new StringWriter();
        boolean posted = NotificationAPI.postNotification(context, intent, "Body", new PrintWriter(sw));
        assertFalse(posted);
        assertTrue(sw.toString().contains("disabled"));
        assertNull(shadowNotificationManager.getNotification("app-disabled-test", 0));
    }

    @Test
    public void supportsActionButtonsReplyMutabilityAndMediaStyle() {
        Intent intent = new Intent();
        intent.putExtra("id", "actions-test");
        intent.putExtra("title", "Player");
        intent.putExtra("type", "media");
        intent.putExtra("media-previous", "echo prev");
        intent.putExtra("media-pause", "echo pause");
        intent.putExtra("media-play", "echo play");
        intent.putExtra("media-next", "echo next");
        intent.putExtra("button_text_1", "Reply");
        intent.putExtra("button_action_1", "termux-toast $REPLY");

        assertTrue(NotificationAPI.postNotification(context, intent, "Now playing", null));

        Notification notification = shadowNotificationManager.getNotification("actions-test", 0);
        assertNotNull(notification);
        assertNotNull(notification.actions);
        assertEquals(5, notification.actions.length);
        assertEquals("android.app.Notification$MediaStyle",
            notification.extras.getString(NotificationCompat.EXTRA_TEMPLATE));

        ShadowPendingIntent mediaIntent = Shadows.shadowOf(notification.actions[0].actionIntent);
        assertNotEquals(0, mediaIntent.getFlags() & PendingIntent.FLAG_IMMUTABLE);
        assertEquals(TermuxConstants.TERMUX_APP.TERMUX_SERVICE_NAME,
            mediaIntent.getSavedIntent().getComponent().getClassName());
    }

    @Test
    @Config(sdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE, application = Application.class)
    public void android14ChecksPostNotificationsAndUsesMutableFlagForReply() {
        ShadowApplication shadowApp = Shadows.shadowOf((Application) context);
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS);

        Intent blockedIntent = new Intent();
        blockedIntent.putExtra("id", "a14-denied");
        StringWriter sw = new StringWriter();
        assertFalse(NotificationAPI.postNotification(context, blockedIntent, "Denied", new PrintWriter(sw)));
        assertTrue(sw.toString().contains("permission"));
        assertNull(shadowNotificationManager.getNotification("a14-denied", 0));

        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        Intent replyIntent = new Intent();
        replyIntent.putExtra("id", "a14-reply");
        replyIntent.putExtra("button_text_1", "Reply");
        replyIntent.putExtra("button_action_1", "termux-toast $REPLY");

        assertTrue(NotificationAPI.postNotification(context, replyIntent, "Prompt", null));
        Notification notification = shadowNotificationManager.getNotification("a14-reply", 0);
        assertNotNull(notification);
        assertNotNull(notification.actions);
        assertEquals(1, notification.actions.length);

        ShadowPendingIntent replyPending = Shadows.shadowOf(notification.actions[0].actionIntent);
        assertNotEquals(0, replyPending.getFlags() & PendingIntent.FLAG_MUTABLE);
        assertEquals("NotificationReply", replyPending.getSavedIntent().getStringExtra("api_method"));

        Intent serviceActionIntent = new Intent();
        serviceActionIntent.putExtra("id", "a14-service-action");
        serviceActionIntent.putExtra("button_text_1", "Run");
        serviceActionIntent.putExtra("button_action_1", "echo ok");
        assertTrue(NotificationAPI.postNotification(context, serviceActionIntent, "Action", null));
        Notification serviceActionNotification = shadowNotificationManager.getNotification("a14-service-action", 0);
        assertNotNull(serviceActionNotification);
        assertTrue(serviceActionNotification.actions[0].actionIntent.isForegroundService());
    }

    @Test
    @Config(sdk = Build.VERSION_CODES.N, application = Application.class)
    public void android7PostsNotificationWithoutChannels() {
        Intent intent = new Intent();
        intent.putExtra("id", "n-test");
        intent.putExtra("title", "Android 7");
        intent.putExtra("channel", "ignored-on-n");

        assertTrue(NotificationAPI.postNotification(context, intent, "Works on API 24", null));
        Notification notification = shadowNotificationManager.getNotification("n-test", 0);
        assertNotNull(notification);
        assertEquals("Android 7", notification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE));
    }

    @Test
    public void nextRequestCodeIncrementsMonotonically() {
        int first = PendingIntentUtils.getNextRequestCode(context);
        int second = PendingIntentUtils.getNextRequestCode(context);
        assertEquals(first + 1, second);
    }

    @Test
    public void customChannelAndPriorityMappingWorkOnAndroidOPlus() {
        NotificationChannel custom = new NotificationChannel(
            "alerts",
            "Server Alerts",
            NotificationManager.IMPORTANCE_HIGH);
        notificationManager.createNotificationChannel(custom);

        Intent intent = new Intent();
        intent.putExtra("id", "custom-ch-msg");
        intent.putExtra("channel", "alerts");
        intent.putExtra("priority", "high");
        assertTrue(NotificationAPI.postNotification(context, intent, "Alert body", null));
        assertNotNull(shadowNotificationManager.getNotification("custom-ch-msg", 0));

        NotificationChannel disabledCustom = new NotificationChannel(
            "muted",
            "Muted Channel",
            NotificationManager.IMPORTANCE_NONE);
        notificationManager.createNotificationChannel(disabledCustom);

        Intent mutedIntent = new Intent();
        mutedIntent.putExtra("id", "muted-msg");
        mutedIntent.putExtra("channel", "muted");
        StringWriter sw = new StringWriter();
        assertFalse(NotificationAPI.postNotification(context, mutedIntent, "Should be blocked", new PrintWriter(sw)));
        assertTrue(sw.toString().contains("muted"));
        assertNull(shadowNotificationManager.getNotification("muted-msg", 0));
    }

    @Test
    public void ensureDefaultChannelRegistersCategoryEarlyAndPreservesDisabledState() {
        assertNull(notificationManager.getNotificationChannel(NotificationAPI.DEFAULT_CHANNEL_ID));

        NotificationAPI.ensureDefaultChannel(context);

        NotificationChannel registered = notificationManager.getNotificationChannel(NotificationAPI.DEFAULT_CHANNEL_ID);
        assertNotNull(registered);
        assertEquals(NotificationAPI.DEFAULT_CHANNEL_NAME, registered.getName().toString());
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, registered.getImportance());

        // Calling again must not override user-disabled importance
        notificationManager.deleteNotificationChannel(NotificationAPI.DEFAULT_CHANNEL_ID);
        notificationManager.createNotificationChannel(new NotificationChannel(
            NotificationAPI.DEFAULT_CHANNEL_ID,
            NotificationAPI.DEFAULT_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_NONE));
        NotificationAPI.ensureDefaultChannel(context);

        NotificationChannel afterReCheck = notificationManager.getNotificationChannel(NotificationAPI.DEFAULT_CHANNEL_ID);
        assertNotNull(afterReCheck);
        assertEquals(NotificationManager.IMPORTANCE_NONE, afterReCheck.getImportance());
    }

    @Test
    public void resultReturnerPreserves64BitApiServerStartTime() {
        long largeStartTime = 2616735471L;
        Intent orig = new Intent();
        orig.putExtra("api_server_pid", 12345);
        orig.putExtra("api_server_uid", 10268);
        orig.putExtra("api_server_starttime", largeStartTime);

        Intent copied = new Intent();
        ResultReturner.copyIntentExtras(orig, copied);

        assertEquals(largeStartTime, copied.getLongExtra("api_server_starttime", -1L));
        String label = ResultReturner.getApiServerLabel(copied);
        assertTrue(label.contains("starttime=2616735471"));
    }
}
