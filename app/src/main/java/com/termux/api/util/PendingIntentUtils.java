/*
 * Adapted from termux/termux-api (GPL-3.0-only).
 * Modified for Modern Termux Advanced (2026-12-18).
 */
package com.termux.api.util;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.PendingIntentCompat;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Provides Android 7-17 compatible {@link PendingIntent} wrappers via {@link PendingIntentCompat}
 * and internal request codes for built-in Modern Termux APIs.
 */
public final class PendingIntentUtils {

    private static final String PREFS_NAME = "modern_termux_api_prefs";
    private static final String KEY_LAST_REQUEST_CODE = "last_pending_intent_request_code";
    private static final int INITIAL_REQUEST_CODE = 1000;
    private static final AtomicInteger FALLBACK_COUNTER = new AtomicInteger(INITIAL_REQUEST_CODE);

    private PendingIntentUtils() {
    }

    /**
     * Creates a {@link PendingIntent} targeting a foreground service on API 26+ and a standard
     * service on API 24-25 using {@link PendingIntentCompat} with mandatory immutability.
     */
    public static PendingIntent getServiceOrForegroundService(@NonNull final Context context,
                                                            final int requestCode,
                                                            @NonNull final Intent intent,
                                                            final int flags) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return PendingIntentCompat.getForegroundService(context, requestCode, intent, flags, false);
        }
        return PendingIntentCompat.getService(context, requestCode, intent, flags, false);
    }

    /**
     * Creates a broadcast {@link PendingIntent} via {@link PendingIntentCompat}.
     */
    public static PendingIntent getBroadcast(@NonNull final Context context,
                                             final int requestCode,
                                             @NonNull final Intent intent,
                                             final int flags,
                                             final boolean isMutable) {
        return PendingIntentCompat.getBroadcast(context, requestCode, intent, flags, isMutable);
    }

    /**
     * Returns a monotonically increasing request code backed by internal preferences
     * so action PendingIntents from distinct notifications do not collide.
     */
    public static synchronized int getNextRequestCode(final Context context) {
        if (context == null) {
            int next = FALLBACK_COUNTER.incrementAndGet();
            if (next < INITIAL_REQUEST_CODE || next == Integer.MAX_VALUE) {
                FALLBACK_COUNTER.set(INITIAL_REQUEST_CODE);
                return INITIAL_REQUEST_CODE;
            }
            return next;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs == null) {
            return FALLBACK_COUNTER.incrementAndGet();
        }

        int last = prefs.getInt(KEY_LAST_REQUEST_CODE, INITIAL_REQUEST_CODE);
        int next = (last >= Integer.MAX_VALUE - 1 || last < INITIAL_REQUEST_CODE)
            ? INITIAL_REQUEST_CODE
            : last + 1;
        prefs.edit().putInt(KEY_LAST_REQUEST_CODE, next).apply();
        return next;
    }
}
