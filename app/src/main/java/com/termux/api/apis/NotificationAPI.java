/*
 * Adapted from termux/termux-api (GPL-3.0-only).
 * Modified for Modern Termux Advanced (2026-12-18).
 */
package com.termux.api.apis;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.core.app.NotificationChannelCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.RemoteInput;
import androidx.core.content.ContextCompat;
import androidx.core.util.Pair;

import com.termux.R;
import com.termux.api.TermuxApiReceiver;
import com.termux.api.util.PendingIntentUtils;
import com.termux.api.util.ResultReturner;
import com.termux.shared.logger.Logger;
import com.termux.shared.shell.command.ExecutionCommand;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE;

import java.io.File;
import java.io.PrintWriter;
import java.util.Objects;
import java.util.UUID;

/**
 * Built-in handler for {@code termux-notification}, {@code termux-notification-remove},
 * and {@code termux-notification-channel} requests dispatched via {@link TermuxApiReceiver}.
 * Does not include {@code NotificationListAPI} or {@code NotificationListenerService}.
 */
public class NotificationAPI {

    private static final String LOG_TAG = "NotificationAPI";

    public static final String DEFAULT_CHANNEL_ID = "termux-notification";
    public static final String DEFAULT_CHANNEL_NAME = "Modern Termux Notification API";
    public static final String BIN_SH = TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/bin/sh";
    private static final String KEY_TEXT_REPLY = "TERMUX_TEXT_REPLY";
    private static final String EXTRA_REPLY_CONTENT_TEXT = "modern_reply_content_text";
    private static final int MAX_IMAGE_DIMENSION_PX = 1024;

    /**
     * Show a notification. Driven by the {@code termux-notification} script.
     */
    public static void onReceiveShowNotification(TermuxApiReceiver apiReceiver, final Context context, final Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceiveShowNotification");

        ResultReturner.returnData(apiReceiver, intent, new ResultReturner.WithStringInput() {
            @Override
            public void writeResult(PrintWriter out) {
                postNotification(context, intent, inputString, out);
            }
        });
    }

    /**
     * Builds and posts a notification if app notifications and the
     * {@value #DEFAULT_CHANNEL_NAME} category (plus any custom channel) are enabled.
     */
    public static boolean postNotification(final Context context, final Intent intent, final String inputString, final PrintWriter out) {
        if (context == null || intent == null) return false;

        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        String requestedChannel = intent.getStringExtra("channel");
        String targetChannelId = TextUtils.isEmpty(requestedChannel) ? DEFAULT_CHANNEL_ID : requestedChannel;

        ensureDefaultChannel(manager, priorityFromIntent(intent));

        String gateError = getNotificationBlockReason(context, manager, targetChannelId);
        if (gateError != null) {
            Logger.logWarn(LOG_TAG, gateError);
            if (out != null) {
                out.println(gateError);
            }
            return false;
        }

        Pair<NotificationCompat.Builder, String> pair = buildNotification(context, intent, targetChannelId, inputString);
        NotificationCompat.Builder builder = pair.first;
        String notificationId = pair.second;

        Notification builtNotification = applyMediaStyleIfRequested(context, intent, builder.build());
        return notifySafely(context, manager, notificationId, builtNotification, out);
    }

    static String getNotificationBlockReason(final Context context,
                                             final NotificationManagerCompat manager,
                                             final String targetChannelId) {
        if (!hasPostNotificationPermission(context)) {
            return "Notification permission is not granted for Modern Termux.";
        }
        if (!manager.areNotificationsEnabled()) {
            return "Notifications are disabled for Modern Termux.";
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannelCompat defaultChannel = manager.getNotificationChannelCompat(DEFAULT_CHANNEL_ID);
            if (defaultChannel != null && defaultChannel.getImportance() == NotificationManagerCompat.IMPORTANCE_NONE) {
                return "Notification category '" + DEFAULT_CHANNEL_NAME + "' is disabled.";
            }
            if (!DEFAULT_CHANNEL_ID.equals(targetChannelId)) {
                NotificationChannelCompat customChannel = manager.getNotificationChannelCompat(targetChannelId);
                if (customChannel == null) {
                    return "Notification channel '" + targetChannelId + "' does not exist.";
                }
                if (customChannel.getImportance() == NotificationManagerCompat.IMPORTANCE_NONE) {
                    return "Notification channel '" + targetChannelId + "' is disabled.";
                }
            }
        }
        return null;
    }

    private static boolean hasPostNotificationPermission(final Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    @SuppressLint("MissingPermission")
    private static boolean notifySafely(final Context context,
                                        final NotificationManagerCompat manager,
                                        final String notificationId,
                                        final Notification notification,
                                        final PrintWriter out) {
        if (!hasPostNotificationPermission(context)) {
            if (out != null) {
                out.println("Notification permission is not granted for Modern Termux.");
            }
            return false;
        }
        try {
            manager.notify(notificationId, 0, notification);
            return true;
        } catch (SecurityException e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to post notification", e);
            if (out != null) {
                out.println("Failed to post notification: permission denied.");
            }
            return false;
        }
    }

    /**
     * Ensures the built-in {@value #DEFAULT_CHANNEL_NAME} notification category is
     * registered on Android 8.0+ without overriding an existing user-configured channel.
     */
    public static void ensureDefaultChannel(final Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        ensureDefaultChannel(NotificationManagerCompat.from(context), NotificationManagerCompat.IMPORTANCE_DEFAULT);
    }

    private static void ensureDefaultChannel(final NotificationManagerCompat manager, final int importance) {
        if (manager.getNotificationChannelCompat(DEFAULT_CHANNEL_ID) != null) {
            return;
        }
        NotificationChannelCompat channel = new NotificationChannelCompat.Builder(DEFAULT_CHANNEL_ID, importance)
            .setName(DEFAULT_CHANNEL_NAME)
            .build();
        manager.createNotificationChannel(channel);
    }

    /**
     * Create or delete a notification channel. Driven by {@code termux-notification-channel}.
     */
    public static void onReceiveChannel(TermuxApiReceiver apiReceiver, final Context context, final Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceiveChannel");

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            ResultReturner.returnData(apiReceiver, intent,
                out -> out.println("Notification channels are only available on Android 8.0 and higher, use the options for termux-notification instead."));
            return;
        }

        try {
            NotificationManagerCompat manager = NotificationManagerCompat.from(context);
            String channelId = intent.getStringExtra("id");
            String channelName = intent.getStringExtra("name");

            if (TextUtils.isEmpty(channelId)) {
                ResultReturner.returnData(apiReceiver, intent, out -> out.println("Channel id not specified."));
                return;
            }

            if (intent.getBooleanExtra("delete", false)) {
                manager.deleteNotificationChannel(channelId);
                ResultReturner.returnData(apiReceiver, intent,
                    out -> out.println("Deleted channel with id \"" + channelId + "\"."));
                return;
            }

            if (TextUtils.isEmpty(channelName)) {
                ResultReturner.returnData(apiReceiver, intent, out -> out.println("Cannot create a channel without a name."));
                return;
            }

            NotificationChannelCompat channel = new NotificationChannelCompat.Builder(channelId, priorityFromIntent(intent))
                .setName(channelName)
                .build();
            manager.createNotificationChannel(channel);
            ResultReturner.returnData(apiReceiver, intent,
                out -> out.println("Created channel with id \"" + channelId + "\" and name \"" + channelName + "\"."));
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Could not create/delete channel", e);
            ResultReturner.returnData(apiReceiver, intent, out -> out.println("Could not create/delete channel."));
        }
    }

    public static int priorityFromIntent(Intent intent) {
        String priorityExtra = intent != null ? intent.getStringExtra("priority") : null;
        if (priorityExtra == null) priorityExtra = "default";
        switch (priorityExtra) {
            case "high":
            case "max":
                return NotificationManagerCompat.IMPORTANCE_HIGH;
            case "low":
                return NotificationManagerCompat.IMPORTANCE_LOW;
            case "min":
                return NotificationManagerCompat.IMPORTANCE_MIN;
            default:
                return NotificationManagerCompat.IMPORTANCE_DEFAULT;
        }
    }

    private static int compatPriorityFromIntent(Intent intent) {
        String priorityExtra = intent != null ? intent.getStringExtra("priority") : null;
        if (priorityExtra == null) priorityExtra = "default";
        switch (priorityExtra) {
            case "high":
                return NotificationCompat.PRIORITY_HIGH;
            case "low":
                return NotificationCompat.PRIORITY_LOW;
            case "max":
                return NotificationCompat.PRIORITY_MAX;
            case "min":
                return NotificationCompat.PRIORITY_MIN;
            default:
                return NotificationCompat.PRIORITY_DEFAULT;
        }
    }

    static Pair<NotificationCompat.Builder, String> buildNotification(final Context context,
                                                                      final Intent intent,
                                                                      final String channelId,
                                                                      final String inputString) {
        String title = intent.getStringExtra("title");
        String lightsArgbExtra = intent.getStringExtra("led-color");

        int ledColor = 0;
        if (lightsArgbExtra != null) {
            try {
                ledColor = Integer.parseInt(lightsArgbExtra, 16) | 0xff000000;
            } catch (NumberFormatException e) {
                Logger.logError(LOG_TAG, "Invalid LED color format! Ignoring!");
            }
        }

        int ledOnMs = intent.getIntExtra("led-on", 800);
        int ledOffMs = intent.getIntExtra("led-off", 800);
        long[] vibratePattern = intent.getLongArrayExtra("vibrate");
        boolean useSound = intent.getBooleanExtra("sound", false);
        boolean ongoing = intent.getBooleanExtra("ongoing", false);
        boolean alertOnce = intent.getBooleanExtra("alert-once", false);
        String actionExtra = intent.getStringExtra("action");
        String notificationId = getNotificationId(intent);
        String groupKey = intent.getStringExtra("group");
        String smallIconName = intent.getStringExtra("icon");
        String styleType = intent.getStringExtra("type");

        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, channelId);
        int smallIconResId = resolveSmallIconResId(smallIconName);
        if (smallIconName == null && isMediaStyleRequested(intent, styleType)) {
            smallIconResId = android.R.drawable.ic_media_play;
        }
        notification.setSmallIcon(smallIconResId);
        notification.setColor(0xFF000000);
        notification.setContentTitle(title);
        notification.setPriority(compatPriorityFromIntent(intent));
        notification.setOngoing(ongoing);
        notification.setOnlyAlertOnce(alertOnce);
        notification.setWhen(System.currentTimeMillis());
        notification.setShowWhen(true);

        if (!TextUtils.isEmpty(inputString)) {
            if (inputString.contains("\n")) {
                notification.setStyle(new NotificationCompat.BigTextStyle().bigText(inputString));
            } else {
                notification.setContentText(inputString);
            }
        }

        String imagePath = intent.getStringExtra("image-path");
        if (!TextUtils.isEmpty(imagePath)) {
            Bitmap bitmap = decodeSampledBitmap(imagePath);
            if (bitmap != null) {
                notification.setLargeIcon(bitmap)
                    .setStyle(new NotificationCompat.BigPictureStyle().bigPicture(bitmap));
            }
        }

        if (isMediaStyleRequested(intent, styleType)) {
            String mediaPrevious = intent.getStringExtra("media-previous");
            String mediaPause = intent.getStringExtra("media-pause");
            String mediaPlay = intent.getStringExtra("media-play");
            String mediaNext = intent.getStringExtra("media-next");

            notification.addAction(new NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_previous, "previous", createServiceAction(context, mediaPrevious)).build());
            notification.addAction(new NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_pause, "pause", createServiceAction(context, mediaPause)).build());
            notification.addAction(new NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_play, "play", createServiceAction(context, mediaPlay)).build());
            notification.addAction(new NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_next, "next", createServiceAction(context, mediaNext)).build());
        }

        if (groupKey != null) {
            notification.setGroup(groupKey);
        }

        if (ledColor != 0) {
            notification.setLights(ledColor, ledOnMs, ledOffMs);
            if (vibratePattern == null) {
                // Hack to make LED work without vibrating on pre-Oreo devices.
                vibratePattern = new long[]{0};
            }
        }

        if (vibratePattern != null) {
            long[] vibrateArg = new long[vibratePattern.length + 1];
            System.arraycopy(vibratePattern, 0, vibrateArg, 1, vibratePattern.length);
            notification.setVibrate(vibrateArg);
        }

        if (useSound) {
            notification.setSound(Settings.System.DEFAULT_NOTIFICATION_URI);
        }

        notification.setAutoCancel(true);

        if (actionExtra != null) {
            notification.setContentIntent(createServiceAction(context, actionExtra));
        }

        for (int button = 1; button <= 3; button++) {
            String buttonText = intent.getStringExtra("button_text_" + button);
            String buttonAction = intent.getStringExtra("button_action_" + button);

            if (buttonText != null && buttonAction != null) {
                if (buttonAction.contains("$REPLY")) {
                    notification.addAction(createReplyAction(
                        context, intent, buttonText, buttonAction, notificationId, inputString));
                } else {
                    notification.addAction(new NotificationCompat.Action.Builder(
                        android.R.drawable.ic_input_add, buttonText, createServiceAction(context, buttonAction)).build());
                }
            }
        }

        String onDeleteActionExtra = intent.getStringExtra("on_delete_action");
        if (onDeleteActionExtra != null) {
            // Swipe-dismissal does not grant Android 12+ foreground-service start exemption;
            // route via BroadcastReceiver and guard against ForegroundServiceStartNotAllowedException.
            notification.setDeleteIntent(createBroadcastAction(context, onDeleteActionExtra));
        }

        return new Pair<>(notification, notificationId);
    }

    private static boolean isMediaStyleRequested(final Intent intent, final String styleType) {
        if (!Objects.equals(styleType, "media") || intent == null) return false;
        return intent.getStringExtra("media-previous") != null
            && intent.getStringExtra("media-pause") != null
            && intent.getStringExtra("media-play") != null
            && intent.getStringExtra("media-next") != null;
    }

    private static Notification applyMediaStyleIfRequested(final Context context,
                                                           final Intent intent,
                                                           final Notification builtNotification) {
        String styleType = intent.getStringExtra("type");
        if (!isMediaStyleRequested(intent, styleType)) {
            return builtNotification;
        }
        // Platform Notification.MediaStyle + Notification.Builder.recoverBuilder are available from API 24+,
        // avoiding the deprecated androidx.media:media library while preserving compact 3-button controls.
        try {
            Notification.Builder recovered = Notification.Builder.recoverBuilder(context, builtNotification);
            recovered.setStyle(new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 3));
            return recovered.build();
        } catch (Throwable t) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to apply platform MediaStyle", t);
            return builtNotification;
        }
    }

    /**
     * Resolves {@code --icon} names to lightweight built-in notification vector drawables,
     * avoiding {@code Resources.getIdentifier} and R8 resource-shrinker issues.
     */
    public static int resolveSmallIconResId(final String smallIconName) {
        if (smallIconName == null) {
            return R.drawable.ic_event_note_black_24dp;
        }
        switch (smallIconName) {
            case "info":
                return R.drawable.ic_info_black_24dp;
            case "warning":
                return R.drawable.ic_warning_black_24dp;
            case "error":
                return R.drawable.ic_error_black_24dp;
            case "check_circle":
                return R.drawable.ic_check_circle_black_24dp;
            case "done":
                return R.drawable.ic_done_black_24dp;
            case "file_download":
                return R.drawable.ic_file_download_black_24dp;
            case "notifications":
                return R.drawable.ic_notifications_black_24dp;
            case "alarm":
                return R.drawable.ic_alarm_black_24dp;
            case "build":
                return R.drawable.ic_build_black_24dp;
            case "event_note":
            default:
                return R.drawable.ic_event_note_black_24dp;
        }
    }

    private static Bitmap decodeSampledBitmap(final String imagePath) {
        File imgFile = new File(imagePath);
        if (!imgFile.exists() || !imgFile.isFile()) {
            return null;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(imgFile.getAbsolutePath(), bounds);

            int sampleSize = 1;
            int width = bounds.outWidth;
            int height = bounds.outHeight;
            while (width / sampleSize > MAX_IMAGE_DIMENSION_PX || height / sampleSize > MAX_IMAGE_DIMENSION_PX) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            return BitmapFactory.decodeFile(imgFile.getAbsolutePath(), decodeOpts);
        } catch (OutOfMemoryError | Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to decode notification image: " + imagePath, e);
            return null;
        }
    }

    private static String getNotificationId(Intent intent) {
        String id = intent.getStringExtra("id");
        return TextUtils.isEmpty(id) ? UUID.randomUUID().toString() : id;
    }

    /**
     * Remove a previously shown notification by ID. Driven by {@code termux-notification-remove}.
     */
    public static void onReceiveRemoveNotification(TermuxApiReceiver apiReceiver, final Context context, final Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceiveRemoveNotification");

        ResultReturner.noteDone(apiReceiver, intent);
        String notificationId = intent.getStringExtra("id");
        if (!TextUtils.isEmpty(notificationId)) {
            NotificationManagerCompat.from(context).cancel(notificationId, 0);
        }
    }

    static NotificationCompat.Action createReplyAction(final Context context,
                                                       final Intent intent,
                                                       final String buttonText,
                                                       final String buttonAction,
                                                       final String notificationId,
                                                       final String contentText) {
        RemoteInput remoteInput = new RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel(buttonText)
            .build();

        Intent replyIntent = new Intent(intent);
        replyIntent.removeExtra("socket_input");
        replyIntent.removeExtra("socket_output");
        replyIntent.removeExtra("api_server_pid");
        replyIntent.removeExtra("api_server_uid");
        replyIntent.removeExtra("api_server_starttime");
        replyIntent.setClass(context, TermuxApiReceiver.class);
        replyIntent.putExtra("api_method", "NotificationReply");
        replyIntent.putExtra("id", notificationId);
        replyIntent.putExtra("action", buttonAction);
        if (!TextUtils.isEmpty(contentText)) {
            replyIntent.putExtra(EXTRA_REPLY_CONTENT_TEXT, contentText);
        }

        PendingIntent replyPendingIntent = PendingIntentUtils.getBroadcast(
            context,
            PendingIntentUtils.getNextRequestCode(context),
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            true);

        return new NotificationCompat.Action.Builder(
            R.drawable.ic_event_note_black_24dp,
            buttonText,
            replyPendingIntent)
            .addRemoteInput(remoteInput)
            .build();
    }

    private static CharSequence getMessageText(Intent intent) {
        Bundle remoteInput = RemoteInput.getResultsFromIntent(intent);
        return remoteInput != null ? remoteInput.getCharSequence(KEY_TEXT_REPLY) : null;
    }

    static String shellEscape(CharSequence input) {
        if (input == null) return "\"\"";
        return "\"" + input.toString().replace("\"", "\\\"") + "\"";
    }

    /**
     * Executes a shell action delivered via {@link PendingIntentUtils#getBroadcast}.
     */
    public static void onReceiveAction(final Context context, final Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceiveAction");
        if (context == null || intent == null) return;
        executeShellAction(context, intent.getStringExtra("action"));
    }

    /**
     * Executes a direct-reply action and updates or cancels the notification.
     */
    public static void onReceiveReplyToNotification(final Context context, final Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceiveReplyToNotification");
        if (context == null || intent == null) return;

        CharSequence reply = getMessageText(intent);
        String action = intent.getStringExtra("action");
        if (action != null && reply != null) {
            action = action.replace("$REPLY", shellEscape(reply));
        }

        executeShellAction(context, action);

        String notificationId = intent.getStringExtra("id");
        if (TextUtils.isEmpty(notificationId)) return;

        boolean ongoing = intent.getBooleanExtra("ongoing", false);
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        if (ongoing) {
            String requestedChannel = intent.getStringExtra("channel");
            String targetChannelId = TextUtils.isEmpty(requestedChannel) ? DEFAULT_CHANNEL_ID : requestedChannel;
            if (getNotificationBlockReason(context, manager, targetChannelId) == null) {
                String originalContent = intent.getStringExtra(EXTRA_REPLY_CONTENT_TEXT);
                Notification refreshed = applyMediaStyleIfRequested(
                    context, intent, buildNotification(context, intent, targetChannelId, originalContent).first.build());
                notifySafely(context, manager, notificationId, refreshed, null);
            }
        } else {
            manager.cancel(notificationId, 0);
        }
    }

    private static void executeShellAction(final Context context, final String action) {
        if (TextUtils.isEmpty(action)) return;
        Intent executeIntent = createExecuteIntent(context, action);
        try {
            ContextCompat.startForegroundService(context, executeIntent);
        } catch (Throwable t) {
            Logger.logStackTraceWithMessage(LOG_TAG, "Failed to start TermuxService for notification action", t);
        }
    }

    static Intent createExecuteIntent(final Context context, final String action) {
        ExecutionCommand executionCommand = new ExecutionCommand();
        executionCommand.executableUri = new Uri.Builder().scheme(TERMUX_SERVICE.URI_SCHEME_SERVICE_EXECUTE).path(BIN_SH).build();
        executionCommand.arguments = new String[]{"-c", action};
        executionCommand.runner = ExecutionCommand.Runner.APP_SHELL.getName();

        Intent executionIntent = new Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE, executionCommand.executableUri);
        executionIntent.setClassName(context.getPackageName(), TermuxConstants.TERMUX_APP.TERMUX_SERVICE_NAME);
        executionIntent.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, executionCommand.arguments);
        executionIntent.putExtra(TERMUX_SERVICE.EXTRA_RUNNER, executionCommand.runner);
        executionIntent.putExtra(TERMUX_SERVICE.EXTRA_BACKGROUND, true);
        return executionIntent;
    }

    static PendingIntent createServiceAction(final Context context, final String action) {
        return PendingIntentUtils.getServiceOrForegroundService(
            context,
            PendingIntentUtils.getNextRequestCode(context),
            createExecuteIntent(context, action),
            PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent createBroadcastAction(final Context context, final String action) {
        Intent actionIntent = new Intent(context, TermuxApiReceiver.class);
        actionIntent.putExtra("api_method", "NotificationAction");
        actionIntent.putExtra("action", action);

        return PendingIntentUtils.getBroadcast(
            context,
            PendingIntentUtils.getNextRequestCode(context),
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT,
            false);
    }
}
