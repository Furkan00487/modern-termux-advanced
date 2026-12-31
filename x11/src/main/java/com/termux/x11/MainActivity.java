package com.termux.x11;

import static android.content.pm.PackageManager.PERMISSION_GRANTED;
import static android.os.Build.VERSION.SDK_INT;
import static android.view.KeyEvent.*;
import static android.view.WindowManager.LayoutParams.*;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.app.AppOpsManager;
import android.app.PictureInPictureParams;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Build.VERSION_CODES;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.Rational;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.PointerIcon;
import android.view.Surface;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;
import androidx.compose.ui.platform.ComposeView;
import androidx.core.math.MathUtils;
import androidx.core.view.ViewCompat;

import com.termux.x11.extrakeys.ExtraKeysInfo;
import com.termux.x11.input.InputEventSender;
import com.termux.x11.input.InputStub;
import com.termux.x11.input.TouchInputHandler;
import com.termux.x11.ui.X11DisplayEntry;
import com.termux.x11.ui.X11DisplaysDialogHost;
import com.termux.x11.ui.X11OverlayCallbacks;
import com.termux.x11.ui.X11OverlayHost;
import com.termux.x11.ui.X11OverlayStateHolder;
import com.termux.x11.ui.X11StubHost;
import com.termux.x11.ui.X11TerminalToolbarKt;
import com.termux.x11.ui.X11ToolbarDockPosition;
import com.termux.x11.ui.X11ToolbarHost;
import com.termux.x11.ui.X11ToolbarStateHolder;
import com.termux.x11.utils.ImeHeightProvider;
import com.termux.x11.utils.TermuxX11ExtraKeys;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Keep @SuppressLint("ApplySharedPref")
@SuppressWarnings({"deprecation", "unused"})
public class MainActivity extends AppCompatActivity {
    public static final String ACTION_STOP = "com.termux.x11.ACTION_STOP";
    public static final String ACTION_CUSTOM = "com.termux.x11.ACTION_CUSTOM";

    public static Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable connectRetry = this::tryConnect;
    FrameLayout frm;
    TouchInputHandler mInputHandler;
    protected ICmdEntryInterface service = null;
    public TermuxX11ExtraKeys mExtraKeys;
    private final X11ToolbarStateHolder mToolbarStateHolder = new X11ToolbarStateHolder();
    private boolean mToolbarBound = false;
    private final X11OverlayStateHolder mOverlayStateHolder = new X11OverlayStateHolder();
    private boolean mOverlayBound = false;
    private DisplayManager displayManager;
    private boolean showIMEWhileExternalConnected = true;
    private boolean externalKeyboardConnected = false;
    private View.OnKeyListener mLorieKeyListener;
    boolean useTermuxEKBarBehaviour = false;
    private boolean isInPictureInPictureMode = false;
    /** The display the system letterboxed us on instead of rotating, {@code null} until it does. */
    private Rect orientationDeniedAt = null;
    private String screenIdleTimeoutArmedMode = null; // numeric screenIdleTimeout mode the pending idle check reflects, or null if none pending
    private boolean x11SleepInhibited = false;
    private static final long SYSTEM_RESET_PULSE_MS = 1_000L;
    private final Runnable screenIdleTimeoutCheck = this::checkScreenIdleTimeout;
    private final Runnable endSystemResetPulse = () -> {
        if (!isFinishing() && !isDestroyed())
            checkScreenIdleTimeout();
    };
    private final Runnable preferencesChangedRunnable = this::onPreferencesChangedCallback;
    @Keep private long lastServerHeartbeat; // Kept for JNI activity.cpp compatibility
    private boolean surfacePending;
    /** Aspect ratios outside of the range the device is configured with are rejected by the system. */
    private static final float MIN_PIP_ASPECT_RATIO = getSystemDimenFloat("config_pictureInPictureMinAspectRatio", 1.f / 2.39f);
    private static final float MAX_PIP_ASPECT_RATIO = getSystemDimenFloat("config_pictureInPictureMaxAspectRatio", 2.39f);

    public Prefs prefs;
    LorieApp app;

    private boolean oldFullscreen = false, oldHideCutout = false;
    private OrientationEventListener orientationListener;

    ViewTreeObserver.OnPreDrawListener mOnPredrawListener = new ViewTreeObserver.OnPreDrawListener() {
        @Override
        public boolean onPreDraw() {
            if (!getLorieView().connected())
                return false;

            finishStartupDraw();
            return true;
        }
    };

    private void finishStartupDraw() {
        View content = findViewById(android.R.id.content);
        content.getViewTreeObserver().removeOnPreDrawListener(mOnPredrawListener);
        content.invalidate();
    }

    // "-tag <tag>" windows register here, keyed by tag ("" for the default window). Weakly
    // held so a window that dies without deregistering isn't pinned in memory.
    private static final Map<String, WeakReference<MainActivity>> instances = new HashMap<>();
    private String tag = "";
    private boolean redirected;

    /** Redirects a tagged intent that landed on plain MainActivity to MainActivityTagged. Returns the parsed tag, or null if it relaunched. */
    private String relaunchAsTaggedIfNeeded(Intent intent, boolean finishSelf) {
        // Tag comes from the launch Intent's data: either the host of a "termux-x11-window://<tag>"
        // URI, or a bare schemeless value ("-d <tag>") used as the tag directly.
        Uri docData = intent.getData();
        String tag = docData != null && docData.getHost() != null ? docData.getHost()
                : docData != null && docData.getScheme() == null ? docData.toString() : "";

        if (tag.isEmpty() || this instanceof MainActivityTagged)
            return tag;

        if (finishSelf)
            finish();
        startTaggedActivity(new Intent(intent));
        return null;
    }

    public String getTag() {
        return tag;
    }

    /** The window registered under the given "-tag" argument, or the default window for "". */
    public static MainActivity getInstance(String tag) {
        WeakReference<MainActivity> ref = instances.get(tag == null ? "" : tag);
        return ref != null ? ref.get() : null;
    }

    /** Whichever window currently has input focus, or null if none does. */
    public static MainActivity getFocusedInstance() {
        for (WeakReference<MainActivity> ref : instances.values()) {
            MainActivity a = ref.get();
            if (a != null && a.hasWindowFocus())
                return a;
        }
        return null;
    }

    /** All windows that are currently alive. */
    public static List<MainActivity> getInstances() {
        List<MainActivity> result = new ArrayList<>();
        for (WeakReference<MainActivity> ref : instances.values()) {
            MainActivity a = ref.get();
            if (a != null)
                result.add(a);
        }
        return result;
    }

    private void showDisplaysDialog() {
        List<String> activeTags = new ArrayList<>();
        for (Map.Entry<String, WeakReference<MainActivity>> e : instances.entrySet()) {
            MainActivity a = e.getValue().get();
            if (a != null && a != this && !e.getKey().isEmpty())
                activeTags.add(e.getKey());
        }
        List<X11DisplayEntry> entries = X11DisplaysDialogHost.collectEntries(
                activeTags, app.pendingConnections.keySet(), tag);
        ComposeView composeView = findViewById(R.id.x11_dialog_compose_view);
        if (composeView == null) return;
        X11DisplaysDialogHost.showDisplaysDialog(
                composeView,
                entries,
                selectedTag -> startTaggedActivity(new Intent().setData(Uri.parse(selectedTag))),
                () -> {}
        );
    }

    /** Launches (or switches to) the MainActivityTagged window for the given intent's data. */
    private void startTaggedActivity(Intent intent) {
        intent.setClass(this, MainActivityTagged.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent, freeformActivityOptions());
    }

    /** ActivityOptions requesting freeform windowing mode. */
    private static Bundle freeformActivityOptions() {
        ensureNativeLibraryLoaded();
        ActivityOptions opts = ActivityOptions.makeBasic();
        nativeSetLaunchWindowingModeFreeform(opts);
        return opts.toBundle();
    }

    /** The focused window, or any window that hasn't been garbage-collected yet, or null if none are alive. */
    public static MainActivity getFocusedOrAnyInstance() {
        MainActivity focused = getFocusedInstance();
        if (focused != null)
            return focused;
        for (WeakReference<MainActivity> ref : instances.values()) {
            MainActivity a = ref.get();
            if (a != null)
                return a;
        }
        return null;
    }

    /** Unwraps the {@link MainActivity} a view's {@link Context} was inflated with, if any. */
    public static MainActivity findActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof MainActivity)
                return (MainActivity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    @Override
    @SuppressLint({"AppCompatMethod", "ClickableViewAccessibility", "WrongConstant"})
    protected void onCreate(Bundle savedInstanceState) {
        ensureNativeLibraryLoaded();
        super.onCreate(savedInstanceState);

        app = (LorieApp) getApplication();

        String parsedTag = relaunchAsTaggedIfNeeded(getIntent(), true);
        if (parsedTag == null) {
            redirected = true;
            return;
        }
        tag = parsedTag;

        instances.put(tag, new WeakReference<>(this));

        prefs = app.getPrefs(this);
        int modeValue = Integer.parseInt(prefs.touchMode.get()) - 1;
        if (modeValue > 2)
            prefs.touchMode.put("1");

        oldFullscreen = prefs.fullscreen.get();
        oldHideCutout = prefs.hideCutout.get();

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.main_activity);
        applyWindowSettings();

        frm = findViewById(R.id.frame);
        X11StubHost.bind(
                findViewById(R.id.x11_stub_compose_view),
                () -> startActivity(new Intent(this, LoriePreferences.class) {{ setAction(Intent.ACTION_MAIN); }}),
                this::showDisplaysDialog,
                () -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/termux/termux-x11/blob/master/README.md#running-graphical-applications"))),
                this::finish
        );
        mExtraKeys = new TermuxX11ExtraKeys(this, mToolbarStateHolder);
        initTerminalToolbarComposeView();

        LorieView lorieView = findViewById(R.id.lorieView);
        View lorieParent = (View) lorieView.getParent();

        mInputHandler = new TouchInputHandler(this, new InputEventSender(this, lorieView));
        mLorieKeyListener = (v, k, e) -> {
            InputDevice dev = e.getDevice();
            boolean result = mInputHandler.sendKeyEvent(e);

            // Do not steal dedicated buttons from a full external keyboard.
            if (useTermuxEKBarBehaviour && mExtraKeys != null && (dev == null || dev.isVirtual()))
                mExtraKeys.unsetSpecialKeys();
            return result;
        };

        lorieParent.setOnTouchListener((v, e) -> {
            // Avoid batched MotionEvent objects and reduce potential latency.
            // For reference: https://developer.android.com/develop/ui/views/touch-and-input/stylus-input/advanced-stylus-features#rendering.
            if (SDK_INT < VERSION_CODES.R && e.getAction() == MotionEvent.ACTION_DOWN)
                lorieParent.requestUnbufferedDispatch(e);

            return mInputHandler.handleTouchEvent(lorieParent, lorieView, e);
        });
        lorieParent.setOnHoverListener((v, e) -> mInputHandler.handleTouchEvent(lorieParent, lorieView, e));
        lorieParent.setOnGenericMotionListener((v, e) -> mInputHandler.handleTouchEvent(lorieParent, lorieView, e));
        if (SDK_INT >= VERSION_CODES.O) {
            lorieView.setOnCapturedPointerListener((v, e) -> mInputHandler.handleTouchEvent(lorieView, lorieView, e));
            lorieParent.setOnCapturedPointerListener((v, e) -> mInputHandler.handleTouchEvent(lorieView, lorieView, e));
        }
        lorieView.setOnKeyListener(mLorieKeyListener);

        ComposeView toolbar = getTerminalToolbarComposeView();
        View.OnLayoutChangeListener onMoved = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> updateToolbarBacking();
        toolbar.addOnLayoutChangeListener(onMoved);
        lorieView.addOnLayoutChangeListener(onMoved);

        lorieView.setCallback((screenWidth, screenHeight, inputTransform) -> {
            mInputHandler.handleInputTransformChanged(screenWidth, screenHeight, inputTransform);
            updateToolbarBacking();
        });

        displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        orientationListener = new OrientationEventListener(this) {
            @Override public void onOrientationChanged(int orientation) {
                setTerminalToolbarViewLayout();
            }
        };
        frm.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            String savedPos;
            int savedRotation;

            @Override
            public void onGlobalLayout() {
                Display d = frm.getDisplay();
                String pos = prefs.ekbarPosition.get();
                if ((d != null && savedRotation != d.getRotation()) || !Objects.equals(savedPos, pos)) {
                    savedRotation = d == null ? 0 : d.getRotation();
                    savedPos = pos;
                    setTerminalToolbarViewLayout();
                }
            }
        });

        ImeHeightProvider.assistActivity(this);

        IBinder pendingConnection = app.pendingConnections.remove(tag);
        if (pendingConnection != null)
            connectToService(pendingConnection);

        if (tryConnect()) {
            final View content = findViewById(android.R.id.content);
            content.getViewTreeObserver().addOnPreDrawListener(mOnPredrawListener);
            handler.postDelayed(this::finishStartupDraw, 500);
        }
        onPreferencesChanged("");

        toggleExtraKeys(false, false);

        initOverlayComposeView();

        if (SDK_INT >= VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PERMISSION_GRANTED
                && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, 0);
        }

        findViewById(android.R.id.content).addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> makeSureHelpersAreVisibleAndInScreenBounds());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        relaunchAsTaggedIfNeeded(intent, false);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(connectRetry);
        handler.removeCallbacks(screenIdleTimeoutCheck);
        handler.removeCallbacks(endSystemResetPulse);
        if (mInputHandler != null)
            mInputHandler.onDestroy();
        X11DisplaysDialogHost.hide(findViewById(R.id.x11_dialog_compose_view));
        instances.values().removeIf(ref -> ref.get() == this);
        super.onDestroy();
    }

    // Bind Compose overlay controls (stylus, mouse helper buttons, floating keyboard)
    private void initOverlayComposeView() {
        ComposeView overlay = findViewById(R.id.x11_overlay_compose_view);
        if (overlay == null)
            return;

        overlay.setOnHoverListener((v, e) -> mOverlayStateHolder.isPointInsideOverlay(e.getX(), e.getY()));
        overlay.setOnGenericMotionListener((v, e) -> mOverlayStateHolder.isPointInsideOverlay(e.getX(), e.getY()));

        SharedPreferences sp = prefs != null ? prefs.preferences : null;
        if (sp != null) {
            mOverlayStateHolder.setFloatingKeyboardRatios(
                    sp.getFloat(PREF_FLOATING_KBD_POS_X_RATIO, -1f),
                    sp.getFloat(PREF_FLOATING_KBD_POS_Y_RATIO, -1f));
        }

        if (!mOverlayBound) {
            X11OverlayHost.bind(overlay, mOverlayStateHolder, new X11OverlayCallbacks() {
                @Override
                public void onStylusModeChanged(int mask) {
                    if (mInputHandler != null)
                        mInputHandler.mStylusInputHelperMode = mask;
                }

                @Override
                public void onMouseButtonEvent(int button, boolean pressed) {
                    getLorieView().sendMouseEvent(0, 0, button, pressed, true);
                }

                @Override
                public void onToggleKeyboardVisibility() {
                    toggleKeyboardVisibility();
                }

                @Override
                public void onSaveFloatingKeyboardRatio(float ratioX, float ratioY) {
                    SharedPreferences prefsStore = prefs != null ? prefs.preferences : null;
                    if (prefsStore == null)
                        return;
                    prefsStore.edit()
                            .putFloat(PREF_FLOATING_KBD_POS_X_RATIO, ratioX)
                            .putFloat(PREF_FLOATING_KBD_POS_Y_RATIO, ratioY)
                            .apply();
                }
            });
            mOverlayBound = true;
        }

        if (mInputHandler != null)
            mInputHandler.mStylusInputHelperMode = 1;
        mOverlayStateHolder.resetStylusState();
        showMouseAuxButtons(prefs.showMouseHelper.get());
        showStylusAuxButtons(prefs.showStylusClickOverride.get());
        makeSureHelpersAreVisibleAndInScreenBounds();
    }

    private void showStylusAuxButtons(boolean show) {
        if (getLorieView().connected() && show) {
            mOverlayStateHolder.setStylusVisible(true);
            mOverlayStateHolder.setInPictureInPictureMode(isInPictureInPictureMode);
        } else {
            if (mInputHandler != null)
                mInputHandler.mStylusInputHelperMode = 1;
            mOverlayStateHolder.resetStylusState();
            mOverlayStateHolder.setStylusVisible(false);
        }
    }

    private RectF getVisibleFrmRect() {
        final ComposeView toolbar = getTerminalToolbarComposeView();
        final LorieView lorieView = getLorieView();
        final View sharedParent = (View) frm.getParent(); // also mouse/stylus aux buttons' parent

        // lorieView's available rect already excludes insets/caption/IME, just offset it to sharedParent's coordinates.
        RectF result = new RectF(lorieView.getAvailableRect());
        result.offset(frm.getLeft() + lorieView.getLeft(), frm.getTop() + lorieView.getTop());

        // availableRect only excludes the IME when Reseed is on, so clamp against it unconditionally too.
        result.bottom = Math.min(result.bottom, sharedParent.getHeight() - imeHeight);

        // A bar reserving its own space is already excluded from availableRect.
        if (toolbar.getVisibility() == View.VISIBLE && !isToolbarReservingSpace()) {
            // getLayoutParams() is up to date immediately; getWidth()/getHeight() lag until the next layout pass.
            FrameLayout.LayoutParams toolbarParams = (FrameLayout.LayoutParams) toolbar.getLayoutParams();
            if (mToolbarStateHolder.isExpandedTextInput()) {
                result.bottom = Math.min(result.bottom, sharedParent.getHeight() - imeHeight - toolbarParams.height);
            } else {
                switch (getPagerPosition()) {
                    case PAGER_POSITION_TOP:    result.top    = Math.max(result.top, toolbarParams.height); break;
                    case PAGER_POSITION_BOTTOM: result.bottom = Math.min(result.bottom, sharedParent.getHeight() - imeHeight - toolbarParams.height); break;
                    case PAGER_POSITION_LEFT:   result.left   = Math.max(result.left, toolbarParams.width); break;
                    case PAGER_POSITION_RIGHT:  result.right  = Math.min(result.right, sharedParent.getWidth() - toolbarParams.width); break;
                }
            }
        }
        return result;
    }

    private void makeSureHelpersAreVisibleAndInScreenBounds() {
        final RectF frmRect = getVisibleFrmRect();
        mOverlayStateHolder.updateVisibleBounds(frmRect.left, frmRect.top, frmRect.right, frmRect.bottom, imeHeight);
    }

    public void toggleStylusAuxButtons() {
        showStylusAuxButtons(!mOverlayStateHolder.getStylusVisible());
        makeSureHelpersAreVisibleAndInScreenBounds();
    }

    private void showMouseAuxButtons(boolean show) {
        mOverlayStateHolder.setMouseVisible(getLorieView().connected() && show && "1".equals(prefs.touchMode.get()));
        mOverlayStateHolder.setInPictureInPictureMode(isInPictureInPictureMode);
        makeSureHelpersAreVisibleAndInScreenBounds();
    }

    public void toggleMouseAuxButtons() {
        showMouseAuxButtons(!mOverlayStateHolder.getMouseVisible());
    }

    void connectToService(IBinder ibinder) {
        service = ICmdEntryInterface.Stub.asInterface(ibinder);
        try {
            if (service != null && service.asBinder().isBinderAlive()) {
                Log.v("MainActivity", "Extracting logcat fd.");
                ParcelFileDescriptor logcatOutput = service.getLogcatOutput();
                if (logcatOutput != null)
                    getLorieView().startLogcat(logcatOutput.detachFd());

                tryConnect();
            }
        } catch (Exception e) {
            Log.e("MainActivity", "Something went wrong while we were establishing connection", e);
        }
    }

    /** The X server draws into the surface itself. */
    void windowChanged(Surface surface) {
        if (service == null) {
            surfacePending = true;
            return;
        }

        try {
            service.windowChanged(surface);
            surfacePending = false;
        } catch (RemoteException e) {
            surfacePending = true;
            Log.e("MainActivity", "Failed to hand the surface over to the X server", e);
        }
    }

    void cursorWindowChanged(Surface surface) {
        if (service == null) {
            surfacePending = true;
            return;
        }

        try {
            service.cursorWindowChanged(surface);
        } catch (RemoteException e) {
            surfacePending = true;
            Log.e("MainActivity", "Failed to hand the cursor surface over to the X server", e);
        }
    }

    @Keep
    void onServerHeartbeat(long timestamp) {
        lastServerHeartbeat = timestamp;
        if (surfacePending && service != null && getLorieView().connected())
            getLorieView().sendSurface();
    }

    void disconnectService() {
        service = null;

        Log.v("Lorie", "Disconnected");
        runOnUiThread(() -> { getLorieView().connect(-1); clientConnectedStateChanged(); });
    }

    boolean tryConnect() {
        // A destroyed activity has no native view left and would never become connected
        if (isDestroyed() || getLorieView().connected()) {
            handler.removeCallbacks(connectRetry);
            return false;
        }

        if (service == null) {
            boolean sent = getLorieView().requestConnection();
            scheduleConnect();
            return true;
        }

        try {
            ParcelFileDescriptor fd = service.getXConnection();
            if (fd != null) {
                Log.v("MainActivity", "Extracting X connection socket.");
                getLorieView().connect(fd.detachFd());
                clientConnectedStateChanged();
                getLorieView().sendSurface();
                finishStartupDraw();
                getLorieView().triggerCallback();
                getLorieView().reloadPreferences(prefs);
            } else
                scheduleConnect();
        } catch (Exception e) {
            Log.e("MainActivity", "Something went wrong while we were establishing connection", e);
            service = null;

            scheduleConnect();
        }
        return false;
    }

    void scheduleConnect() {
        handler.removeCallbacks(connectRetry);
        handler.postDelayed(connectRetry, 250);
    }

    public static boolean shouldSkipPreferenceReload(String key) {
        return "additionalKbdVisible".equals(key)
                || PREF_FLOATING_KBD_POS_X_RATIO.equals(key)
                || PREF_FLOATING_KBD_POS_Y_RATIO.equals(key);
    }

    void onPreferencesChanged(String key) {
        if (shouldSkipPreferenceReload(key))
            return;

        handler.removeCallbacks(preferencesChangedRunnable);
        handler.postDelayed(preferencesChangedRunnable, 100);
    }

    @SuppressLint("UnsafeIntentLaunch")
    void onPreferencesChangedCallback() {
        prefs = app.getPrefs(this);

        // There is no way back to the normal size from picture-in-picture, so the window is closed.
        if (isInPictureInPictureMode && !prefs.PIP.get()) {
            finish();
            return;
        }

        applyWindowSettings();
        LorieView lorieView = getLorieView();

        mInputHandler.reloadPreferences(prefs);
        lorieView.reloadPreferences(prefs);

        if (mExtraKeys != null)
            mExtraKeys.reload();
        setTerminalToolbarView();

        lorieView.triggerCallback();

        useTermuxEKBarBehaviour = prefs.useTermuxEKBarBehaviour.get();
        showIMEWhileExternalConnected = prefs.showIMEWhileExternalConnected.get();
        mToolbarStateHolder.setShowImeWhileExternalConnected(showIMEWhileExternalConnected);

        showMouseAuxButtons(prefs.showMouseHelper.get());
        showStylusAuxButtons(prefs.showStylusClickOverride.get());

        updateToolbarAlpha();

        lorieView.requestLayout();
        lorieView.invalidate();

        app.refreshNotificationIfShown();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (redirected)
            return;

        app.onActivityResumed(this);

        orientationListener.enable();
        setTerminalToolbarView();
        getLorieView().requestFocus();

        lastServerHeartbeat = SystemClock.uptimeMillis();
    }

    @Override
    public void onPause() {
        if (redirected) {
            super.onPause();
            return;
        }

        getLorieView().setKeyboardVisible(false);

        orientationListener.disable();
        super.onPause();

        app.onActivityPaused();
    }

    public LorieView getLorieView() {
        return findViewById(R.id.lorieView);
    }

    public ComposeView getTerminalToolbarComposeView() {
        return findViewById(R.id.terminal_toolbar_compose_view);
    }

    private void initTerminalToolbarComposeView() {
        final ComposeView toolbar = getTerminalToolbarComposeView();
        toolbar.setOnHoverListener((v, e) -> true);
        toolbar.setOnGenericMotionListener((v, e) -> true);
        if (SDK_INT >= VERSION_CODES.O) {
            toolbar.setOnCapturedPointerListener((v, e) -> {
                setCapturingEnabled(false);
                return true;
            });
        }
        if (!mToolbarBound) {
            X11ToolbarHost.bind(toolbar, mToolbarStateHolder, mExtraKeys);
            mToolbarBound = true;
        }
    }

    // A bar tied to the keyboard follows the screen reseeding of the keyboard itself, so that
    // the screen either keeps its size or is never covered by the bar.
    private boolean isToolbarReservingSpace() {
        return prefs.hideEKBarWithoutIme.get() ? prefs.Reseed.get() : prefs.adjustHeightForEK.get();
    }

    private float getToolbarAlpha() {
        return isInPictureInPictureMode ? 0.f : 1.f;
    }

    private void updateToolbarAlpha() {
        mToolbarStateHolder.setToolbarAlpha(getToolbarAlpha());
        mToolbarStateHolder.setToolbarOpacity(((float) prefs.opacityEKBar.get()) / 100f);
    }

    private void updateToolbarBacking() {
        LorieView lorieView = getLorieView();
        ComposeView toolbar = getTerminalToolbarComposeView();
        if (lorieView == null || toolbar == null)
            return;
        int[] view = new int[2], location = new int[2];
        lorieView.getLocationInWindow(view);
        toolbar.getLocationInWindow(location);
        Rect picture = lorieView.getInputViewport();
        picture.offset(view[0] - location[0], view[1] - location[1]);
        mToolbarStateHolder.updatePictureRect(picture);
    }

    public void onToolbarPageChanged() {
        setTerminalToolbarViewLayout();
    }

    private void setTerminalToolbarView() {
        final ComposeView toolbar = getTerminalToolbarComposeView();
        ViewGroup parent = (ViewGroup) toolbar.getParent();

        boolean connected = getLorieView().connected();
        String mode = prefs.additionalKbdMode.get();
        boolean showNow = !isInPictureInPictureMode && connected && "on".equals(mode) && prefs.additionalKbdVisible.get()
                && (imeShown || imeAnimating || !prefs.hideEKBarWithoutIme.get());
        boolean showFloatingKeyboard = !isInPictureInPictureMode && connected && "floating".equals(mode);

        toolbar.setVisibility(showNow ? View.VISIBLE : View.INVISIBLE);

        if (showNow) {
            if (mExtraKeys != null && mToolbarStateHolder.getExtraKeysInfo() == null)
                mExtraKeys.reload();
            toolbar.bringToFront();
        } else {
            if (parent.indexOfChild(toolbar) != 0) {
                parent.removeView(toolbar);
                parent.addView(toolbar, 0);
            }
            if (mExtraKeys != null)
                mExtraKeys.releaseAllSpecialKeys();
            if (!connected)
                mToolbarStateHolder.restorePage(X11TerminalToolbarKt.X11_TOOLBAR_PAGE_EXTRA_KEYS);
        }

        mOverlayStateHolder.setFloatingKeyboardVisible(showFloatingKeyboard);
        mOverlayStateHolder.setInPictureInPictureMode(isInPictureInPictureMode);
        View overlayView = findViewById(R.id.x11_overlay_compose_view);
        if (overlayView != null && connected)
            overlayView.bringToFront();
        if (showNow)
            toolbar.bringToFront();
        View dialogView = findViewById(R.id.x11_dialog_compose_view);
        if (dialogView != null && dialogView.getVisibility() == View.VISIBLE)
            dialogView.bringToFront();

        setTerminalToolbarViewLayout();
        getLorieView().requestFocus();
    }

    // Keep in sync with Surface.ROTATION_*
    public static final int PAGER_POSITION_TOP = 0, PAGER_POSITION_LEFT = 1, PAGER_POSITION_BOTTOM = 2, PAGER_POSITION_RIGHT = 3;
    public int getPagerPosition() {
        String _pos = prefs.ekbarPosition.get();
        int pos = "top".equals(_pos) ? PAGER_POSITION_TOP : "left".equals(_pos) ? PAGER_POSITION_LEFT : "bottom".equals(_pos) ? PAGER_POSITION_BOTTOM : "right".equals(_pos) ? PAGER_POSITION_RIGHT : 0;
        if (prefs.ekbarPositionIgnoreOrientation.get()) {
            Display dpy = displayManager.getDisplay(Display.DEFAULT_DISPLAY);
            if (dpy != null)
                pos = (pos + dpy.getRotation()) % 4;
        }
        return pos;
    }

    private static X11ToolbarDockPosition toDockPosition(int pos) {
        switch (pos) {
            case PAGER_POSITION_TOP: return X11ToolbarDockPosition.TOP;
            case PAGER_POSITION_LEFT: return X11ToolbarDockPosition.LEFT;
            case PAGER_POSITION_RIGHT: return X11ToolbarDockPosition.RIGHT;
            default: return X11ToolbarDockPosition.BOTTOM;
        }
    }

    @SuppressLint("RtlHardcoded")
    private void setTerminalToolbarViewLayout() {
        handler.post(() -> {
            final ComposeView toolbar = getTerminalToolbarComposeView();
            boolean showNow = toolbar.getVisibility() == View.VISIBLE;
            ExtraKeysInfo extraKeysInfo = mExtraKeys == null ? null : mExtraKeys.getExtraKeysInfo();
            int rowCount = extraKeysInfo == null ? 0 : extraKeysInfo.getMatrix().length;
            float density = getResources().getDisplayMetrics().density;
            FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) toolbar.getLayoutParams();
            int pos = getPagerPosition();
            mToolbarStateHolder.setDockPosition(toDockPosition(pos));

            boolean expandedTextInput = mToolbarStateHolder.isExpandedTextInput();
            boolean leaving = prefs.hideEKBarWithoutIme.get() && !imeShown;
            if (expandedTextInput) {
                layoutParams.width = frm.getWidth();
                layoutParams.height = Math.round(X11TerminalToolbarKt.X11_TOOLBAR_TEXT_INPUT_MIN_HEIGHT_DP * density);
                layoutParams.gravity = Gravity.BOTTOM | Gravity.LEFT;
                ekbarContentInset = 0;
            } else if (pos == PAGER_POSITION_LEFT || pos == PAGER_POSITION_RIGHT) {
                layoutParams.width = Math.round(X11TerminalToolbarKt.X11_TOOLBAR_VERTICAL_COL_WIDTH_DP * density * rowCount);
                layoutParams.height = Math.max(0, frm.getHeight() - imeHeight);
                layoutParams.gravity = (pos == PAGER_POSITION_LEFT ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP;
                ekbarContentInset = showNow && !leaving && isToolbarReservingSpace() ? layoutParams.width : 0;
            } else {
                int minHeight = mToolbarStateHolder.getCurrentPage() == X11TerminalToolbarKt.X11_TOOLBAR_PAGE_TEXT_INPUT
                        ? Math.round(X11TerminalToolbarKt.X11_TOOLBAR_TEXT_INPUT_MIN_HEIGHT_DP * density)
                        : 0;
                layoutParams.width = frm.getWidth();
                layoutParams.height = Math.max(Math.round(X11TerminalToolbarKt.X11_TOOLBAR_HORIZONTAL_ROW_HEIGHT_DP * density * rowCount), minHeight);
                layoutParams.gravity = (pos == PAGER_POSITION_TOP ? Gravity.TOP : Gravity.BOTTOM) | Gravity.LEFT;
                ekbarContentInset = showNow && !leaving && isToolbarReservingSpace() ? layoutParams.height : 0;
            }
            toolbar.setLayoutParams(layoutParams);

            applyContentInsets();
            makeSureHelpersAreVisibleAndInScreenBounds();
        });
    }

    private int ekbarContentInset = 0;
    private int imeHeight = 0;
    private boolean imeShown = false;
    private boolean imeAnimating = false;
    private boolean imeToggled = false;

    private void applyContentInsets() {
        int pos = getPagerPosition();
        boolean expandedTextInput = mToolbarStateHolder.isExpandedTextInput();
        // Only a bar at the bottom (or expanded text input) has to step aside for the keyboard.
        int bottomMargin = (pos == PAGER_POSITION_BOTTOM || expandedTextInput) ? imeHeight : 0;

        // A bottom bar reserving its own space always sits right above the keyboard via bottomMargin,
        // so content must stop there too, regardless of Reseed.
        boolean barReservesKeyboardSpace = pos == PAGER_POSITION_BOTTOM && ekbarContentInset > 0;
        int imeContentInset = barReservesKeyboardSpace ? bottomMargin : (prefs.Reseed.get() ? imeHeight : 0);

        getLorieView().setContentInsets(pos == PAGER_POSITION_LEFT ? ekbarContentInset : 0,
                pos == PAGER_POSITION_TOP ? ekbarContentInset : 0,
                pos == PAGER_POSITION_RIGHT ? ekbarContentInset : 0,
                imeContentInset + (pos == PAGER_POSITION_BOTTOM ? ekbarContentInset : 0));
        getLorieView().setObscuredBottom(imeHeight - imeContentInset);

        ComposeView toolbar = getTerminalToolbarComposeView();
        ViewGroup.MarginLayoutParams toolbarParams = (ViewGroup.MarginLayoutParams) toolbar.getLayoutParams();
        if (toolbarParams.bottomMargin != bottomMargin) {
            toolbarParams.bottomMargin = bottomMargin;
            toolbar.setLayoutParams(toolbarParams);
        }
    }

    public void setIme(int height, boolean shown) {
        boolean affectsExtraKeys = imeShown != shown && prefs.hideEKBarWithoutIme.get();
        // Reported on every insets dispatch, but relaying out the bar for it must not become a loop.
        if (imeHeight == height && imeShown == shown)
            return;

        imeToggled |= imeShown != shown;
        imeHeight = height;
        imeShown = shown;
        // The animation offsets the bar from its final place, so it has to be there already.
        applyContentInsets();
        if (affectsExtraKeys)
            setTerminalToolbarView();
        else
            setTerminalToolbarViewLayout();
    }

    public void startImeAnimation() {
        imeAnimating = true;
        imeToggled = false;
    }

    public void animateIme(int height, float fraction) {
        ComposeView toolbar = getTerminalToolbarComposeView();
        float offset = imeHeight - height;
        // A bar which comes and goes with the keyboard also has to travel its own height.
        if (imeToggled && prefs.hideEKBarWithoutIme.get()) {
            float visibility = imeShown ? fraction : 1 - fraction;
            offset += (1 - visibility) * toolbar.getLayoutParams().height;
            mToolbarStateHolder.setToolbarAlpha(getToolbarAlpha() * visibility);
        }
        toolbar.setTranslationY(getPagerPosition() == PAGER_POSITION_BOTTOM ? offset : 0);
    }

    public void endImeAnimation() {
        imeAnimating = false;
        getTerminalToolbarComposeView().setTranslationY(0);
        if (!imeShown && prefs.hideEKBarWithoutIme.get())
            setTerminalToolbarView();
        updateToolbarAlpha();
        updateToolbarBacking();
    }

    static final String PREF_FLOATING_KBD_POS_X_RATIO = "floatingKeyboardPosXRatio";
    static final String PREF_FLOATING_KBD_POS_Y_RATIO = "floatingKeyboardPosYRatio";

    public static float computeNormalizedRatio(float pos, float min, float max) {
        float span = max - min;
        if (span <= 0f)
            return 0f;
        return MathUtils.clamp((pos - min) / span, 0f, 1f);
    }

    public static float resolveCoordinateFromRatio(float ratio, float min, float max) {
        if (max <= min)
            return min;
        return MathUtils.clamp(min + MathUtils.clamp(ratio, 0f, 1f) * (max - min), min, max);
    }

    public static PointF resolveFloatingKeyboardPosition(
            boolean dragging,
            float currentX,
            float currentY,
            float ratioX,
            float ratioY,
            float minX,
            float maxX,
            float minY,
            float restMaxY,
            float clampMaxY) {
        if (dragging || ratioX < 0f || ratioY < 0f) {
            return new PointF(
                    MathUtils.clamp(currentX, minX, maxX),
                    MathUtils.clamp(currentY, minY, clampMaxY));
        }
        float targetX = resolveCoordinateFromRatio(ratioX, minX, maxX);
        float targetY = resolveCoordinateFromRatio(ratioY, minY, restMaxY);
        return new PointF(
                MathUtils.clamp(targetX, minX, maxX),
                MathUtils.clamp(targetY, minY, clampMaxY));
    }

    public void toggleExtraKeys(boolean visible, boolean saveState) {
        boolean enabled = "on".equals(prefs.additionalKbdMode.get());

        if (enabled && getLorieView().connected() && saveState)
            prefs.additionalKbdVisible.put(visible);

        setTerminalToolbarView();
    }

    public void toggleExtraKeys() {
        toggleExtraKeys(getTerminalToolbarComposeView().getVisibility() != View.VISIBLE, true);
    }

    public boolean handleKey(KeyEvent e) {
        return mLorieKeyListener.onKey(getLorieView(), e.getKeyCode(), e);
    }

    int orientation, densityDpi;

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (redirected)
            return;

        if (newConfig.orientation != orientation)
            getLorieView().setKeyboardVisible(false);

        if (newConfig.densityDpi != densityDpi)
            orientationDeniedAt = null;

        orientation = newConfig.orientation;
        densityDpi = newConfig.densityDpi;
        mOverlayStateHolder.resetRestingBottom();
        applyWindowSettings();
        setTerminalToolbarView();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        // The system bars come back when the window loses focus.
        if (hasFocus && !redirected) {
            applyImmersiveMode();
            LorieView.markUserActivity();
            handler.removeCallbacks(screenIdleTimeoutCheck);
            checkScreenIdleTimeout();
        }
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        if (redirected)
            return;

        LorieView.markUserActivity();
        handler.removeCallbacks(screenIdleTimeoutCheck);
        checkScreenIdleTimeout();
    }

    private void applyImmersiveMode() {
        boolean isFullscreen = prefs.fullscreen.get();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(!isFullscreen);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                if (!isFullscreen)
                    controller.show(WindowInsets.Type.systemBars());
                else {
                    controller.hide(WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            }
        } else
            getWindow().getDecorView().setSystemUiVisibility(!isFullscreen ? 0 :
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void setWindowFlag(int flag, boolean enabled) {
        if (((getWindow().getAttributes().flags & flag) != 0) == enabled)
            return;

        if (enabled)
            getWindow().addFlags(flag);
        else
            getWindow().clearFlags(flag);
    }

    /** Updates active sleep inhibition state (X11 ScreenSaverSuspend or D-Bus Inhibit) and re-evaluates keep-screen-on immediately. */
    void setX11SleepInhibited(boolean inhibited) {
        runOnUiThread(() -> {
            if (x11SleepInhibited == inhibited)
                return;
            if (x11SleepInhibited && !inhibited)
                LorieView.markUserActivity();
            x11SleepInhibited = inhibited;
            handler.removeCallbacks(screenIdleTimeoutCheck);
            handler.removeCallbacks(endSystemResetPulse);
            screenIdleTimeoutArmedMode = null;
            checkScreenIdleTimeout();
        });
    }

    /** Refreshes user idle activity when an X11 or D-Bus client resets the screen saver. */
    void onX11ScreenSaverReset() {
        runOnUiThread(() -> {
            if (redirected || !getLorieView().connected())
                return;
            LorieView.markUserActivity();
            if (x11SleepInhibited)
                return;
            handler.removeCallbacks(screenIdleTimeoutCheck);
            handler.removeCallbacks(endSystemResetPulse);
            if ("system".equals(prefs.screenIdleTimeout.get()) && hasWindowFocus()) {
                // WMS uses ON_AFTER_RELEASE for FLAG_KEEP_SCREEN_ON, so a brief pulse resets the system timeout.
                setWindowFlag(FLAG_KEEP_SCREEN_ON, true);
                handler.postDelayed(endSystemResetPulse, SYSTEM_RESET_PULSE_MS);
            } else {
                checkScreenIdleTimeout();
            }
        });
    }

    /** Keeps or drops the screen-on flag based on elapsed idle time, rescheduling itself for the remaining time. */
    private void checkScreenIdleTimeout() {
        String mode = prefs.screenIdleTimeout.get();
        long systemTimeoutMs = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 0);
        long elapsed = (System.nanoTime() / 1_000_000L) - LorieView.getLastInputTimestamp();
        ScreenIdlePolicy.Decision decision = ScreenIdlePolicy.evaluate(
                getLorieView().connected(),
                x11SleepInhibited,
                mode,
                systemTimeoutMs,
                elapsed);
        screenIdleTimeoutArmedMode = decision.armedMode;
        setWindowFlag(FLAG_KEEP_SCREEN_ON, decision.keepScreenOn);
        if (decision.delayMs >= 0)
            handler.postDelayed(screenIdleTimeoutCheck, decision.delayMs);
    }

    /** Syncs screenIdleTimeout state/timer to the current preference without extending an already-scheduled check. */
    private void applyScreenIdleTimeout() {
        String mode = prefs.screenIdleTimeout.get();
        boolean connected = getLorieView().connected();
        if (!connected || x11SleepInhibited || "never".equals(mode) || "system".equals(mode)) {
            handler.removeCallbacks(screenIdleTimeoutCheck);
            handler.removeCallbacks(endSystemResetPulse);
            screenIdleTimeoutArmedMode = null;
            ScreenIdlePolicy.Decision decision = ScreenIdlePolicy.evaluate(connected, x11SleepInhibited, mode, 0, 0);
            setWindowFlag(FLAG_KEEP_SCREEN_ON, decision.keepScreenOn);
        } else if (!mode.equals(screenIdleTimeoutArmedMode)) {
            handler.removeCallbacks(screenIdleTimeoutCheck);
            checkScreenIdleTimeout();
        }
    }

    void applyWindowSettings() {
        Window window = getWindow();
        boolean fullscreen = prefs.fullscreen.get();
        boolean hideCutout = prefs.hideCutout.get();

        // Recreating would take the window out of picture-in-picture, so it waits for the normal size.
        if (!isInPictureInPictureMode && (oldHideCutout != hideCutout || oldFullscreen != fullscreen)) {
            oldHideCutout = hideCutout;
            oldFullscreen = fullscreen;
            // For some reason cutout or fullscreen change makes layout calculations wrong and invalid.
            // I did not find simple and reliable way to fix it so it is better to start from the beginning.
            recreate();
            return;
        }

        int requestedOrientation;
        switch (isInMultiWindowMode() ? "auto" : prefs.forceOrientation.get()) {
            case "portrait": requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT; break;
            case "landscape": requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE; break;
            case "reverse portrait": requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT; break;
            case "reverse landscape": requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE; break;
            default: requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        }

        // A display ignoring orientation requests letterboxes the window into the requested
        // proportions instead of rotating, leaving the rest of the screen unusable. The request is
        // retried once the display changes, the next one may well honour it.
        if (SDK_INT >= VERSION_CODES.R) {
            WindowManager wm = getWindowManager();
            Rect display = wm.getMaximumWindowMetrics().getBounds();
            if (requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED && !wm.getCurrentWindowMetrics().getBounds().equals(display))
                orientationDeniedAt = display;
            if (display.equals(orientationDeniedAt))
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        }

        if (getRequestedOrientation() != requestedOrientation)
            setRequestedOrientation(requestedOrientation);

        if (SDK_INT >= VERSION_CODES.P) {
            WindowManager.LayoutParams attributes = window.getAttributes();
            int cutoutMode = !hideCutout ? LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER :
                    (SDK_INT >= VERSION_CODES.R ? LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES);
            if (attributes.layoutInDisplayCutoutMode != cutoutMode) {
                attributes.layoutInDisplayCutoutMode = cutoutMode;
                window.setAttributes(attributes);
            }
        }

        setWindowFlag(FLAG_FULLSCREEN, fullscreen);
        applyScreenIdleTimeout();
        applyImmersiveMode();

        View contentChild = ((FrameLayout) findViewById(android.R.id.content)).getChildAt(0);
        if (contentChild.getFitsSystemWindows() == fullscreen) {
            contentChild.setFitsSystemWindows(!fullscreen);
            ViewCompat.requestApplyInsets(contentChild);
        }
    }

    @Override
    public void onBackPressed() {
    }

    private static float getSystemDimenFloat(String name, float fallback) {
        Resources resources = Resources.getSystem();
        TypedValue value = new TypedValue();
        int id = resources.getIdentifier(name, "dimen", "android");
        if (id != 0)
            resources.getValue(id, value, true);
        return value.type == TypedValue.TYPE_FLOAT ? value.getFloat() : fallback;
    }

    public static boolean hasPipPermission(@NonNull Context context) {
        AppOpsManager appOpsManager = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
        if (appOpsManager == null)
            return false;
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            return appOpsManager.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        else
            return appOpsManager.checkOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), context.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    @RequiresApi(api = VERSION_CODES.O)
    @Override
    public void onUserLeaveHint() {
        if (redirected || !prefs.PIP.get() || !hasPipPermission(this) || !getLorieView().connected())
            return;

        PictureInPictureParams.Builder params = new PictureInPictureParams.Builder();
        Rational aspectRatio = getLorieView().getScreenAspectRatio();
        if (aspectRatio != null) {
            float clamped = MathUtils.clamp(aspectRatio.floatValue(), MIN_PIP_ASPECT_RATIO, MAX_PIP_ASPECT_RATIO);
            if (clamped != aspectRatio.floatValue())
                // Truncating instead of rounding keeps the ratio from landing back outside of the range.
                aspectRatio = clamped > 1 ? new Rational((int) (clamped * 1000), 1000) : new Rational(1000, (int) (1000 / clamped));
            params.setAspectRatio(aspectRatio);
        }

        getLorieView().freezeDimensions(true);
        if (!enterPictureInPictureMode(params.build()))
            getLorieView().freezeDimensions(false);
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, @NonNull Configuration newConfig) {
        this.isInPictureInPictureMode = isInPictureInPictureMode;
        getLorieView().onPictureInPictureModeChanged(isInPictureInPictureMode);
        updateToolbarAlpha();
        mOverlayStateHolder.setInPictureInPictureMode(isInPictureInPictureMode);
        setTerminalToolbarView();
        if (!isInPictureInPictureMode)
            applyWindowSettings();

        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
    }

    /**
     * Manually toggle soft keyboard visibility
     */
    public void toggleKeyboardVisibility() {
        Log.d("MainActivity", "Toggling keyboard visibility");
        LorieView view = getLorieView();
        if (!externalKeyboardConnected || showIMEWhileExternalConnected)
            view.toggleKeyboardVisible();
        else
            view.setKeyboardVisible(false);
    }

    void clientConnectedStateChanged() {
        runOnUiThread(()-> {
            boolean connected = getLorieView().connected();
            lastServerHeartbeat = SystemClock.uptimeMillis();
            if (!connected) {
                x11SleepInhibited = false;
                setCapturingEnabled(false);
                getLorieView().setKeyboardVisible(false);
            } else if (mExtraKeys != null) {
                mExtraKeys.releaseAllSpecialKeys();
            }

            // A picture-in-picture window has nothing to show without a client, and there is no way
            // back to the normal size from it, so the window is closed.
            if (!connected && isInPictureInPictureMode) {
                finish();
                return;
            }

            setTerminalToolbarView();
            mOverlayStateHolder.setMouseVisible(prefs.showMouseHelper.get() && "1".equals(prefs.touchMode.get()) && connected);
            if (!connected) {
                if (mInputHandler != null)
                    mInputHandler.mStylusInputHelperMode = 1;
                mOverlayStateHolder.resetStylusState();
                mOverlayStateHolder.setStylusVisible(false);
            } else {
                mOverlayStateHolder.setStylusVisible(prefs.showStylusClickOverride.get());
            }
            findViewById(R.id.x11_overlay_compose_view).setVisibility(connected ? View.VISIBLE : View.GONE);
            findViewById(R.id.x11_stub_compose_view).setVisibility(connected ? View.GONE : View.VISIBLE);
            getLorieView().setVisibility(connected?View.VISIBLE:View.INVISIBLE);

            // We should recover connection in the case if file descriptor for some reason was broken...
            if (!connected) {
                getLorieView().recreateCursorSurface();
                tryConnect();
            } else
                getLorieView().setPointerIcon(PointerIcon.getSystemIcon(this, PointerIcon.TYPE_NULL));

            applyWindowSettings();
        });
    }

    public void getRealMetrics(DisplayMetrics m) {
        if (getLorieView() != null && getLorieView().getDisplay() != null)
            getLorieView().getDisplay().getRealMetrics(m);
    }

    public void setCapturingEnabled(boolean enabled) {
        if (mInputHandler != null)
            mInputHandler.setCapturingEnabled(enabled);
    }

    public void setExternalKeyboardConnected(boolean connected) {
        externalKeyboardConnected = connected;
        mToolbarStateHolder.setExternalKeyboardConnected(connected);
        if (connected && !showIMEWhileExternalConnected)
            getLorieView().setKeyboardVisible(false);
        getLorieView().requestFocus();
    }

    private static native void nativeSetLaunchWindowingModeFreeform(Object activityOptions);

    private static volatile boolean nativeLoaded = false;

    private static void ensureNativeLibraryLoaded() {
        if (!nativeLoaded) {
            synchronized (MainActivity.class) {
                if (!nativeLoaded) {
                    System.loadLibrary("Xlorie");
                    nativeLoaded = true;
                }
            }
        }
    }

    public static class MainActivityTagged extends MainActivity {
    }
}
