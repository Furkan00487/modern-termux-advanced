package com.termux.x11.utils;

import static com.termux.x11.extrakeys.ExtraKeysConstants.PRIMARY_KEY_CODES_FOR_STRINGS;
import static java.nio.charset.StandardCharsets.UTF_8;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.termux.x11.LoriePreferences;
import com.termux.x11.MainActivity;
import com.termux.x11.R;
import com.termux.x11.extrakeys.ExtraKeyButton;
import com.termux.x11.extrakeys.ExtraKeysConstants;
import com.termux.x11.extrakeys.ExtraKeysInfo;
import com.termux.x11.extrakeys.SpecialButton;
import com.termux.x11.ui.X11SpecialKeyVisualState;
import com.termux.x11.ui.X11ToolbarCallbacks;
import com.termux.x11.ui.X11ToolbarStateHolder;

import org.json.JSONException;

public class TermuxX11ExtraKeys implements X11ToolbarCallbacks {
    @SuppressWarnings("FieldCanBeLocal")
    private static final String LOG_TAG = "TermuxX11ExtraKeys";
    private final MainActivity mActivity;
    private final X11ToolbarStateHolder mStateHolder;
    private final ClipboardManager mClipboardManager;
    private ExtraKeysInfo mExtraKeysInfo;

    private boolean ctrlDown;
    private boolean altDown;
    private boolean shiftDown;
    private boolean metaDown;

    /** Defines the key for extra keys */
    public static final String DEFAULT_IVALUE_EXTRA_KEYS = "[['ESC','/',{key: '-', popup: '|'},'HOME','UP',{key: 'END', popup: 'ZOOM_IN'},{key: 'PGUP', popup: 'ZOOM_OUT'},{key: 'KEYBOARD', popup: 'ZOOM_RESET'}], ['TAB','CTRL','ALT','LEFT','DOWN','RIGHT','PGDN','PREFERENCES']]"; // Double row

    public TermuxX11ExtraKeys(@NonNull MainActivity activity, @NonNull X11ToolbarStateHolder stateHolder) {
        mActivity = activity;
        mStateHolder = stateHolder;
        mClipboardManager = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    static final String ACTION_START_PREFERENCES_ACTIVITY = "com.termux.x11.start_preferences_activity";

    @Override
    public void onExtraKeyClick(@NonNull ExtraKeyButton buttonInfo) {
        if (buttonInfo.macro) {
            String[] keys = buttonInfo.key.split(" ");
            boolean ctrlDown = false, altDown = false, shiftDown = false, metaDown = false, fnDown = false;
            for (String key : keys) {
                if (SpecialButton.CTRL.getKey().equals(key))
                    ctrlDown = true;
                else if (SpecialButton.ALT.getKey().equals(key))
                    altDown = true;
                else if (SpecialButton.SHIFT.getKey().equals(key))
                    shiftDown = true;
                else if (SpecialButton.META.getKey().equals(key))
                    metaDown = true;
                else if (SpecialButton.FN.getKey().equals(key))
                    fnDown = true;
            }

            for (String key : keys) {
                if (!SpecialButton.CTRL.getKey().equals(key)
                        && !SpecialButton.ALT.getKey().equals(key)
                        && !SpecialButton.SHIFT.getKey().equals(key)
                        && !SpecialButton.META.getKey().equals(key)
                        && !SpecialButton.FN.getKey().equals(key))
                    onLorieExtraKeyButtonClick(null, key, ctrlDown, altDown, shiftDown, metaDown, fnDown);
            }

            if (ctrlDown || altDown || shiftDown || metaDown || fnDown) {
                onLorieExtraKeyButtonClick(null, null, false, false, false, false, false);
                unsetSpecialKeys();
            }
        } else {
            onLorieExtraKeyButtonClick(null, buttonInfo.key, false, false, false, false, false);
        }
    }

    @Override
    public void onSpecialButtonStateChanged(@NonNull SpecialButton button, boolean active) {
        if (button == SpecialButton.CTRL) {
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_CTRL_LEFT, active);
        } else if (button == SpecialButton.ALT) {
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_ALT_LEFT, active);
        } else if (button == SpecialButton.SHIFT) {
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_SHIFT_LEFT, active);
        } else if (button == SpecialButton.META) {
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_META_LEFT, active);
        }
    }

    @Override
    public boolean onSendText(@NonNull String text) {
        String textToSend = text.isEmpty() ? "\n" : text;
        mActivity.getLorieView().sendTextEvent(textToSend.getBytes(UTF_8));
        return true;
    }

    @Override
    public void onPageChanged(int page) {
        if (page == 0) {
            mActivity.getLorieView().requestFocus();
        }
        mActivity.onToolbarPageChanged();
    }

    @Override
    public void onTextInputFocusChanged(boolean focused) {
        // Focus is managed inside X11TextInputPage.
    }

    protected void onTerminalExtraKeyButtonClick(@SuppressWarnings("unused") View view, String key, boolean ctrlDown, boolean altDown, boolean shiftDown, boolean metaDown, @SuppressWarnings("unused") boolean fnDown) {
        if (this.ctrlDown != ctrlDown) {
            this.ctrlDown = ctrlDown;
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_CTRL_LEFT, ctrlDown);
        }

        if (this.altDown != altDown) {
            this.altDown = altDown;
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_ALT_LEFT, altDown);
        }

        if (this.shiftDown != shiftDown) {
            this.shiftDown = shiftDown;
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_SHIFT_LEFT, shiftDown);
        }

        if (this.metaDown != metaDown) {
            this.metaDown = metaDown;
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_META_LEFT, metaDown);
        }

        if (PRIMARY_KEY_CODES_FOR_STRINGS.containsKey(key)) {
            Integer keyCode = PRIMARY_KEY_CODES_FOR_STRINGS.get(key);
            if (keyCode == null) return;

            mActivity.getLorieView().sendKeyEvent(0, keyCode, true);
            mActivity.getLorieView().sendKeyEvent(0, keyCode, false);
            if (mActivity.prefs.useTermuxEKBarBehaviour.get())
                unsetSpecialKeys();
        } else if (key != null) {
            // not a control char
            mActivity.getLorieView().sendTextEvent(key.getBytes(UTF_8));
            if (mActivity.prefs.useTermuxEKBarBehaviour.get())
                unsetSpecialKeys();
        }
    }

    public void reload() {
        setExtraKeys();
        mStateHolder.updateMatrix(mExtraKeysInfo);
    }

    private void unsetIfActive(SpecialButton button, int keyCode) {
        if (mStateHolder.getSpecialButtonState(button) == X11SpecialKeyVisualState.ACTIVE) {
            mStateHolder.readSpecialButton(button, true);
            mActivity.getLorieView().sendKeyEvent(0, keyCode, false);
        }
    }

    public void unsetSpecialKeys() {
        unsetIfActive(SpecialButton.CTRL, KeyEvent.KEYCODE_CTRL_LEFT);
        unsetIfActive(SpecialButton.ALT, KeyEvent.KEYCODE_ALT_LEFT);
        unsetIfActive(SpecialButton.SHIFT, KeyEvent.KEYCODE_SHIFT_LEFT);
        unsetIfActive(SpecialButton.META, KeyEvent.KEYCODE_META_LEFT);
    }

    public void releaseAllSpecialKeys() {
        for (SpecialButton button : mStateHolder.releaseAllSpecialButtons()) {
            onSpecialButtonStateChanged(button, false);
        }
    }

    public void withoutCtrlAlt(Runnable keys) {
        boolean ctrl = Boolean.TRUE.equals(mStateHolder.readSpecialButton(SpecialButton.CTRL, false));
        boolean alt = Boolean.TRUE.equals(mStateHolder.readSpecialButton(SpecialButton.ALT, false));

        if (ctrl)
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_CTRL_LEFT, false);
        if (alt)
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_ALT_LEFT, false);
        if (ctrl || alt)
            SystemClock.sleep(10);

        keys.run();

        if (!ctrl && !alt)
            return;

        SystemClock.sleep(10);
        if (ctrl)
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_CTRL_LEFT, true);
        if (alt)
            mActivity.getLorieView().sendKeyEvent(0, KeyEvent.KEYCODE_ALT_LEFT, true);
    }

    public void onLorieExtraKeyButtonClick(View view, String key, boolean ctrlDown, boolean altDown, boolean shiftDown, boolean metaDown, boolean fnDown) {
        if ("KEYBOARD".equals(key))
            mActivity.toggleKeyboardVisibility();
        else if ("DRAWER".equals(key) || "PREFERENCES".equals(key))
            mActivity.startActivity(new Intent(mActivity, LoriePreferences.class) {{ setAction(ACTION_START_PREFERENCES_ACTIVITY); }});
        else if ("EXIT".equals(key))
            mActivity.finish();
        else if ("PASTE".equals(key)) {
            ClipData clipData = mClipboardManager.getPrimaryClip();
            if (clipData != null) {
                CharSequence pasted = clipData.getItemAt(0).coerceToText(mActivity);
                if (!TextUtils.isEmpty(pasted))
                    mActivity.getLorieView().sendTextEvent(pasted.toString().getBytes(UTF_8));
            }
        } else if ("MOUSE_HELPER".equals(key))
            mActivity.toggleMouseAuxButtons();
        else if ("STYLUS_HELPER".equals(key))
            mActivity.toggleStylusAuxButtons();
        else if ("ZOOM_IN".equals(key))
            mActivity.getLorieView().adjustRendererZoom(25);
        else if ("ZOOM_OUT".equals(key))
            mActivity.getLorieView().adjustRendererZoom(-25);
        else if ("ZOOM_RESET".equals(key))
            mActivity.getLorieView().resetRendererZoom();
        else
            onTerminalExtraKeyButtonClick(view, key, ctrlDown, altDown, shiftDown, metaDown, fnDown);
    }

    /**
     * Set the terminal extra keys and style.
     */
    public void setExtraKeys() {
        mExtraKeysInfo = null;

        try {
            String extrakeys = mActivity.prefs.extra_keys_config.get();
            mExtraKeysInfo = new ExtraKeysInfo(extrakeys, "extra-keys-style", ExtraKeysConstants.CONTROL_CHARS_ALIASES);
        } catch (JSONException e) {
            Toast.makeText(mActivity, mActivity.getString(R.string.lorie_extra_keys_load_error, e.toString()), Toast.LENGTH_LONG).show();
            Log.e(LOG_TAG, "Could not load and set the \"extra-keys\" property from the properties file: ", e);

            try {
                mExtraKeysInfo = new ExtraKeysInfo(TermuxX11ExtraKeys.DEFAULT_IVALUE_EXTRA_KEYS, "default", ExtraKeysConstants.CONTROL_CHARS_ALIASES);
            } catch (JSONException e2) {
                Toast.makeText(mActivity, mActivity.getString(R.string.lorie_extra_keys_default_error), Toast.LENGTH_LONG).show();
                Log.e(LOG_TAG, "Could create default extra keys: ", e);
                mExtraKeysInfo = null;
            }
        }
    }

    public ExtraKeysInfo getExtraKeysInfo() {
        if (mExtraKeysInfo == null)
            setExtraKeys();
        return mExtraKeysInfo;
    }
}
