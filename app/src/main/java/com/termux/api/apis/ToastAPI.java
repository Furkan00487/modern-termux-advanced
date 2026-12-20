/*
 * Adapted from termux/termux-api (GPL-3.0-only).
 * Modified for Modern Termux Advanced (2026-12-16).
 */
package com.termux.api.apis;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.api.TermuxApiReceiver;
import com.termux.api.util.ResultReturner;
import com.termux.shared.logger.Logger;

import java.io.PrintWriter;

/**
 * Built-in handler for {@code termux-toast} requests dispatched via {@link TermuxApiReceiver}.
 */
public class ToastAPI {

    private static final String LOG_TAG = "ToastAPI";

    public static void onReceive(TermuxApiReceiver apiReceiver, final Context context, Intent intent) {
        Logger.logDebug(LOG_TAG, "onReceive");

        final int durationExtra = intent.getBooleanExtra("short", false) ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG;
        final int backgroundColor = getColorExtra(intent, "background", Color.GRAY);
        final int textColor = getColorExtra(intent, "text_color", Color.WHITE);
        final int gravity = getGravityExtra(intent);

        ResultReturner.returnData(apiReceiver, intent, new ResultReturner.WithStringInput() {
            @Override
            public void writeResult(PrintWriter out) {
                if (TextUtils.isEmpty(inputString)) {
                    return;
                }
                showToast(context, inputString, durationExtra, backgroundColor, textColor, gravity);
            }
        });
    }

    public static void showToast(final Context context,
                                 final String text,
                                 final int duration,
                                 final int backgroundColor,
                                 final int textColor,
                                 final int gravity) {
        if (context == null || TextUtils.isEmpty(text)) return;

        final Context toastContext = context.getApplicationContext() != null
            ? context.getApplicationContext()
            : context;

        Runnable showAction = () -> {
            Toast toast = Toast.makeText(toastContext, text, duration);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                applyLegacyToastStyling(toast, backgroundColor, textColor, gravity);
            }
            toast.show();
        };

        if (Looper.myLooper() == Looper.getMainLooper()) {
            showAction.run();
        } else {
            new Handler(Looper.getMainLooper()).post(showAction);
        }
    }

    // Toast.getView() and setGravity() are deprecated in Android 11 (API 30) and return null / no-op
    // on standard text toasts; keep legacy styling strictly isolated to API 24-29.
    @SuppressWarnings("deprecation")
    private static void applyLegacyToastStyling(Toast toast, int backgroundColor, int textColor, int gravity) {
        View toastView = toast.getView();
        if (toastView != null) {
            Drawable background = toastView.getBackground();
            if (background != null) {
                background.setTint(backgroundColor);
            }
            TextView textView = toastView.findViewById(android.R.id.message);
            if (textView != null) {
                textView.setTextColor(textColor);
            }
        }
        toast.setGravity(gravity, 0, 0);
    }

    public static int getColorExtra(Intent intent, String extra, int defaultColor) {
        int color = defaultColor;

        if (intent != null && intent.hasExtra(extra)) {
            String colorExtra = intent.getStringExtra(extra);
            if (colorExtra != null) {
                try {
                    color = Color.parseColor(colorExtra);
                } catch (IllegalArgumentException e) {
                    Logger.logError(LOG_TAG, String.format("Failed to parse color '%s' for '%s'", colorExtra, extra));
                }
            }
        }
        return color;
    }

    public static int getGravityExtra(Intent intent) {
        String extraGravity = intent != null ? intent.getStringExtra("gravity") : null;

        switch (extraGravity == null ? "" : extraGravity) {
            case "top":
                return Gravity.TOP;
            case "bottom":
                return Gravity.BOTTOM;
            case "middle":
            default:
                return Gravity.CENTER;
        }
    }
}
