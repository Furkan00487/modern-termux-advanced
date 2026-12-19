package com.termux.shared.interact;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.termux.shared.R;

public class MessageDialogUtils {

    private static final float DIALOG_CORNER_RADIUS_DP = 32f;
    private static final float MESSAGE_BOX_CORNER_RADIUS_DP = 18f;
    private static final float DIALOG_INSET_DP = 16f;

    /**
     * Show a message in a dialog
     *
     * @param context The {@link Context} to use to start the dialog. An {@link android.app.Activity} {@link Context}
     *                must be passed, otherwise exceptions will be thrown.
     * @param titleText The title text of the dialog.
     * @param messageText The message text of the dialog.
     * @param onDismiss The {@link DialogInterface.OnDismissListener} to run when dialog is dismissed.
     */
    public static void showMessage(Context context, String titleText, String messageText, final DialogInterface.OnDismissListener onDismiss) {
        showMessage(context, titleText, messageText, null, null, null, null, onDismiss);
    }

    /**
     * Show a message in a dialog styled with Modern Termux AMOLED dark surfaces and Neon Cyan accents.
     *
     * @param context The {@link Context} to use to start the dialog. An {@link android.app.Activity} {@link Context}
     *                must be passed, otherwise exceptions will be thrown.
     * @param titleText The title text of the dialog.
     * @param messageText The message text of the dialog.
     * @param positiveText The positive button text of the dialog.
     * @param onPositiveButton The {@link DialogInterface.OnClickListener} to run when positive button
     *                         is pressed.
     * @param negativeText The negative button text of the dialog. If this is {@code null}, then
     *                         negative button will not be shown.
     * @param onNegativeButton The {@link DialogInterface.OnClickListener} to run when negative button
     *                         is pressed.
     * @param onDismiss The {@link DialogInterface.OnDismissListener} to run when dialog is dismissed.
     */
    public static void showMessage(Context context, String titleText, String messageText,
                                   String positiveText,
                                   final DialogInterface.OnClickListener onPositiveButton,
                                   String negativeText,
                                   final DialogInterface.OnClickListener onNegativeButton,
                                   final DialogInterface.OnDismissListener onDismiss) {

        AlertDialog.Builder builder = new AlertDialog.Builder(
            context,
            androidx.appcompat.R.style.Theme_AppCompat_Dialog_Alert);

        LayoutInflater inflater = (LayoutInflater) context.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        View view = inflater != null ? inflater.inflate(R.layout.dialog_show_message, null) : null;
        if (view != null) {
            builder.setView(view);

            TextView titleView = view.findViewById(R.id.dialog_title);
            if (titleView != null)
                titleView.setText(titleText);

            View messageContainer = view.findViewById(R.id.dialog_message_container);
            if (messageContainer != null) {
                float density = context.getResources().getDisplayMetrics().density;
                GradientDrawable boxBackground = new GradientDrawable();
                boxBackground.setColor(ContextCompat.getColor(context, R.color.dialog_surface_container_lowest));
                boxBackground.setCornerRadius(MESSAGE_BOX_CORNER_RADIUS_DP * density);
                boxBackground.setStroke(
                    Math.max(1, Math.round(density)),
                    ContextCompat.getColor(context, R.color.dialog_outline_variant));
                messageContainer.setBackground(boxBackground);
            }

            TextView messageView = view.findViewById(R.id.dialog_message);
            if (messageView != null)
                messageView.setText(messageText);
        }

        if (positiveText == null)
            positiveText = context.getString(android.R.string.ok);
        builder.setPositiveButton(positiveText, onPositiveButton);

        if (negativeText != null)
            builder.setNegativeButton(negativeText, onNegativeButton);

        if (onDismiss != null)
            builder.setOnDismissListener(onDismiss);

        AlertDialog dialog = builder.create();

        dialog.setOnShowListener(dialogInterface -> {
            Window window = dialog.getWindow();
            if (window != null) {
                float density = context.getResources().getDisplayMetrics().density;
                GradientDrawable background = new GradientDrawable();
                background.setColor(ContextCompat.getColor(context, R.color.dialog_surface_container_high));
                background.setCornerRadius(DIALOG_CORNER_RADIUS_DP * density);
                background.setStroke(
                    Math.max(1, Math.round(density)),
                    ContextCompat.getColor(context, R.color.dialog_outline_variant));
                int inset = Math.round(DIALOG_INSET_DP * density);
                window.setBackgroundDrawable(new InsetDrawable(background, inset));
            }
            Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (positiveButton != null)
                positiveButton.setTextColor(ContextCompat.getColor(context, R.color.dialog_neon_cyan));
            Button negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (negativeButton != null)
                negativeButton.setTextColor(ContextCompat.getColor(context, R.color.dialog_text_secondary));
        });

        dialog.show();
    }

    public static void exitAppWithErrorMessage(Context context, String titleText, String messageText) {
        showMessage(context, titleText, messageText, dialog -> System.exit(0));
    }

}
