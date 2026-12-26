package com.termux.app;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.RelativeLayout;
import android.widget.Toast;

import com.termux.R;
import com.termux.app.api.file.FileReceiverActivity;
import com.termux.app.terminal.TermuxActivityRootView;
import com.termux.app.terminal.TermuxTerminalSessionActivityClient;
import com.termux.app.terminal.io.TermuxTerminalExtraKeys;
import com.termux.shared.activities.ReportActivity;
import com.termux.shared.activity.ActivityUtils;
import com.termux.shared.activity.media.AppCompatActivityUtils;
import com.termux.shared.android.PermissionUtils;
import com.termux.shared.data.DataUtils;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_ACTIVITY;
import com.termux.app.activities.HelpActivity;
import com.termux.app.activities.SettingsActivity;
import com.termux.app.activities.TermuxWebViewerActivity;
import com.termux.shared.interact.ShareUtils;
import com.termux.shared.webkit.TermuxWebViewHelper;
import com.termux.shared.termux.crash.TermuxCrashUtils;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.app.terminal.io.FullScreenWorkAround;
import com.termux.app.terminal.TermuxTerminalViewClient;
import com.termux.app.ui.DrawerSessionItem;
import com.termux.app.ui.TerminalMenuAction;
import com.termux.app.ui.TerminalMenuConfig;
import com.termux.app.ui.TermuxDrawerCallbacks;
import com.termux.app.ui.TermuxDrawerHost;
import com.termux.app.ui.TermuxDrawerStateHolder;
import com.termux.app.ui.TermuxTerminalDialogHost;
import com.termux.app.ui.TermuxToolbarCallbacks;
import com.termux.app.ui.TermuxToolbarHost;
import com.termux.app.ui.TermuxToolbarStateHolder;
import com.termux.shared.termux.extrakeys.ExtraKeyButton;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxUtils;
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties;
import com.termux.shared.termux.theme.TermuxThemeUtils;
import com.termux.shared.theme.NightMode;
import com.termux.shared.view.ViewUtils;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.compose.ui.platform.ComposeView;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import kotlin.Unit;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A terminal emulator activity.
 * <p/>
 * See
 * <ul>
 * <li>http://www.mongrel-phones.com.au/default/how_to_make_a_local_service_and_bind_to_it_in_android</li>
 * <li>https://code.google.com/p/android/issues/detail?id=6426</li>
 * </ul>
 * about memory leaks.
 */
public final class TermuxActivity extends AppCompatActivity implements ServiceConnection {

    /**
     * The connection to the {@link TermuxService}. Requested in {@link #onCreate(Bundle)} with a call to
     * {@link #bindService(Intent, ServiceConnection, int)}, and obtained and stored in
     * {@link #onServiceConnected(ComponentName, IBinder)}.
     */
    TermuxService mTermuxService;

    /**
     * The {@link TerminalView} shown in  {@link TermuxActivity} that displays the terminal.
     */
    TerminalView mTerminalView;

    /**
     *  The {@link TerminalViewClient} interface implementation to allow for communication between
     *  {@link TerminalView} and {@link TermuxActivity}.
     */
    TermuxTerminalViewClient mTermuxTerminalViewClient;

    /**
     *  The {@link TerminalSessionClient} interface implementation to allow for communication between
     *  {@link TerminalSession} and {@link TermuxActivity}.
     */
    TermuxTerminalSessionActivityClient mTermuxTerminalSessionActivityClient;

    /**
     * Termux app shared preferences manager.
     */
    private TermuxAppSharedPreferences mPreferences;

    /**
     * Termux app SharedProperties loaded from termux.properties
     */
    private TermuxAppSharedProperties mProperties;

    /**
     * The root view of the {@link TermuxActivity}.
     */
    TermuxActivityRootView mTermuxActivityRootView;

    /**
     * The space at the bottom of {@link @mTermuxActivityRootView} of the {@link TermuxActivity}.
     */
    View mTermuxActivityBottomSpaceView;

    /**
     * Reusable Compose overlay host for terminal dialogs.
     */
    private ComposeView mTerminalDialogComposeView;

    /**
     * Compose host for the terminal extra keys toolbar.
     */
    private ComposeView mTerminalToolbarComposeView;

    /**
     * Compose state holder for the terminal extra keys toolbar.
     */
    private TermuxToolbarStateHolder mToolbarStateHolder;

    /**
     * The client for the terminal extra keys toolbar.
     */
    TermuxTerminalExtraKeys mTermuxTerminalExtraKeys;

    /**
     * Compose state holder for the terminal sessions drawer.
     */
    private TermuxDrawerStateHolder mDrawerStateHolder;

    /**
     * The {@link TermuxActivity} broadcast receiver for various things like terminal style configuration changes.
     */
    private final BroadcastReceiver mTermuxActivityBroadcastReceiver = new TermuxActivityBroadcastReceiver();

    private OnBackPressedCallback mDrawerBackCallback;

    private final ActivityResultLauncher<Intent> mManageStoragePermissionLauncher =
        registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> requestStoragePermission(true)
        );

    /**
     * The last toast shown, used cancel current toast before showing new in {@link #showToast(String, boolean)}.
     */
    Toast mLastToast;

    /**
     * If between onResume() and onStop(). Note that only one session is in the foreground of the terminal view at the
     * time, so if the session causing a change is not in the foreground it should probably be treated as background.
     */
    private boolean mIsVisible;

    /**
     * If onResume() was called after onCreate().
     */
    private boolean mIsOnResumeAfterOnCreate = false;

    /**
     * If activity was restarted like due to call to {@link #recreate()} after receiving
     * {@link TERMUX_ACTIVITY#ACTION_RELOAD_STYLE}, system dark night mode was changed or activity
     * was killed by android.
     */
    private boolean mIsActivityRecreated = false;

    /**
     * The {@link TermuxActivity} is in an invalid state and must not be run.
     */
    private boolean mIsInvalidState;

    private int mNavBarHeight;

    private float mTerminalToolbarDefaultHeight;

    private static final String ARG_TERMINAL_TOOLBAR_TEXT_INPUT = "terminal_toolbar_text_input";
    private static final String ARG_TERMINAL_TOOLBAR_PAGE = "terminal_toolbar_page";
    private static final String ARG_ACTIVITY_RECREATED = "activity_recreated";

    private static final String LOG_TAG = "TermuxActivity";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        Logger.logDebug(LOG_TAG, "onCreate");
        mIsOnResumeAfterOnCreate = true;

        if (savedInstanceState != null)
            mIsActivityRecreated = savedInstanceState.getBoolean(ARG_ACTIVITY_RECREATED, false);

        // Delete ReportInfo serialized object files from cache older than 14 days
        ReportActivity.deleteReportInfoFilesOlderThanXDays(this, 14, false);

        // Load Termux app SharedProperties from disk
        mProperties = TermuxAppSharedProperties.getProperties();
        reloadProperties();

        setActivityTheme();

        EdgeToEdge.enable(
            this,
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT)
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
        }

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_termux);

        // Load termux shared preferences
        // This will also fail if TermuxConstants.TERMUX_PACKAGE_NAME does not equal applicationId
        mPreferences = TermuxAppSharedPreferences.build(this, true);
        if (mPreferences == null) {
            // An AlertDialog should have shown to kill the app, so we don't continue running activity code
            mIsInvalidState = true;
            return;
        }

        setMargins();

        mTermuxActivityRootView = findViewById(R.id.activity_termux_root_view);
        mTermuxActivityRootView.setActivity(this);
        mTermuxActivityBottomSpaceView = findViewById(R.id.activity_termux_bottom_space_view);
        mTerminalDialogComposeView = findViewById(R.id.terminal_dialog_compose_view);
        mTermuxActivityRootView.setOnApplyWindowInsetsListener(new TermuxActivityRootView.WindowInsetsListener());

        View content = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            mNavBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            return ViewCompat.onApplyWindowInsets(v, insets);
        });

        if (mProperties.isUsingFullScreen()) {
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
            controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsetsCompat.Type.statusBars());
        }

        mDrawerBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                getDrawer().closeDrawers();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, mDrawerBackCallback);
        DrawerLayout drawerLayout = getDrawer();
        drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override
            public void onDrawerOpened(@NonNull View drawerView) {
                mDrawerBackCallback.setEnabled(true);
            }

            @Override
            public void onDrawerClosed(@NonNull View drawerView) {
                mDrawerBackCallback.setEnabled(false);
            }
        });
        drawerLayout.post(() -> mDrawerBackCallback.setEnabled(drawerLayout.isDrawerOpen(Gravity.START)));

        setTermuxTerminalViewAndClients();

        setTerminalToolbarView(savedInstanceState);

        setTermuxDrawerView();

        FileReceiverActivity.updateFileReceiverActivityComponentsState(this);

        try {
            // Start the {@link TermuxService} and make it run regardless of who is bound to it
            Intent serviceIntent = new Intent(this, TermuxService.class);
            startService(serviceIntent);

            // Attempt to bind to the service, this will call the {@link #onServiceConnected(ComponentName, IBinder)}
            // callback if it succeeds.
            if (!bindService(serviceIntent, this, 0))
                throw new RuntimeException("bindService() failed");
        } catch (Exception e) {
            Logger.logStackTraceWithMessage(LOG_TAG,"TermuxActivity failed to start TermuxService", e);
            Logger.showToast(this,
                getString(e.getMessage() != null && e.getMessage().contains("app is in background") ?
                    R.string.error_termux_service_start_failed_bg : R.string.error_termux_service_start_failed_general),
                true);
            mIsInvalidState = true;
            return;
        }

        // Send the {@link TermuxConstants#BROADCAST_TERMUX_OPENED} broadcast to notify apps that Termux
        // app has been opened.
        TermuxUtils.sendTermuxOpenedBroadcast(this);
    }

    @Override
    public void onStart() {
        super.onStart();

        Logger.logDebug(LOG_TAG, "onStart");

        if (mIsInvalidState) return;

        mIsVisible = true;

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onStart();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onStart();

        if (mPreferences.isTerminalMarginAdjustmentEnabled())
            addTermuxActivityRootViewGlobalLayoutListener();

        registerTermuxActivityBroadcastReceiver();
    }

    @Override
    public void onResume() {
        super.onResume();

        Logger.logVerbose(LOG_TAG, "onResume");

        if (mIsInvalidState) return;

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onResume();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onResume();

        // Check if a crash happened on last run of the app or if a plugin crashed and show a
        // notification with the crash details if it did
        TermuxCrashUtils.notifyAppCrashFromCrashLogFile(this, LOG_TAG);

        mIsOnResumeAfterOnCreate = false;
    }

    @Override
    protected void onStop() {
        super.onStop();

        Logger.logDebug(LOG_TAG, "onStop");

        if (mIsInvalidState) return;

        mIsVisible = false;

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onStop();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onStop();

        removeTermuxActivityRootViewGlobalLayoutListener();

        unregisterTermuxActivityBroadcastReceiver();
        getDrawer().closeDrawers();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Logger.logDebug(LOG_TAG, "onDestroy");

        if (mIsInvalidState) return;

        if (mTermuxService != null) {
            // Do not leave service and session clients with references to activity.
            mTermuxService.unsetTermuxTerminalSessionClient();
            mTermuxService = null;
        }

        try {
            unbindService(this);
        } catch (Exception e) {
            // ignore.
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle savedInstanceState) {
        Logger.logVerbose(LOG_TAG, "onSaveInstanceState");

        super.onSaveInstanceState(savedInstanceState);
        saveTerminalToolbarTextInput(savedInstanceState);
        savedInstanceState.putBoolean(ARG_ACTIVITY_RECREATED, true);
    }





    /**
     * Part of the {@link ServiceConnection} interface. The service is bound with
     * {@link #bindService(Intent, ServiceConnection, int)} in {@link #onCreate(Bundle)} which will cause a call to this
     * callback method.
     */
    @Override
    public void onServiceConnected(ComponentName componentName, IBinder service) {
        Logger.logDebug(LOG_TAG, "onServiceConnected");

        mTermuxService = ((TermuxService.LocalBinder) service).service;

        termuxSessionListNotifyUpdated();

        final Intent intent = getIntent();
        setIntent(null);

        if (mTermuxService.isTermuxSessionsEmpty()) {
            if (mIsVisible) {
                TermuxInstaller.setupBootstrapIfNeeded(TermuxActivity.this, () -> {
                    if (mTermuxService == null) return; // Activity might have been destroyed.
                    try {
                        boolean launchFailsafe = false;
                        if (intent != null && intent.getExtras() != null) {
                            launchFailsafe = intent.getExtras().getBoolean(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false);
                        }
                        mTermuxTerminalSessionActivityClient.addNewSession(launchFailsafe, null);
                    } catch (WindowManager.BadTokenException e) {
                        // Activity finished - ignore.
                    }
                });
            } else {
                // The service connected while not in foreground - just bail out.
                finishActivityIfNotFinishing();
            }
        } else {
            // If termux was started from launcher "New session" shortcut and activity is recreated,
            // then the original intent will be re-delivered, resulting in a new session being re-added
            // each time.
            if (!mIsActivityRecreated && intent != null && Intent.ACTION_RUN.equals(intent.getAction())) {
                // Android 7.1 app shortcut from res/xml/shortcuts.xml.
                boolean isFailSafe = intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_FAILSAFE_SESSION, false);
                mTermuxTerminalSessionActivityClient.addNewSession(isFailSafe, null);
            } else {
                mTermuxTerminalSessionActivityClient.setCurrentSession(mTermuxTerminalSessionActivityClient.getCurrentStoredSessionOrLast());
            }
        }

        // Update the {@link TerminalSession} and {@link TerminalEmulator} clients.
        mTermuxService.setTermuxTerminalSessionClient(mTermuxTerminalSessionActivityClient);
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        Logger.logDebug(LOG_TAG, "onServiceDisconnected");

        // Respect being stopped from the {@link TermuxService} notification action.
        finishActivityIfNotFinishing();
    }






    private void reloadProperties() {
        mProperties.loadTermuxPropertiesFromDisk();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onReloadProperties();
    }



    private void setActivityTheme() {
        // Update NightMode.APP_NIGHT_MODE
        TermuxThemeUtils.setAppNightMode(mProperties.getNightMode());

        // Set activity night mode. If NightMode.SYSTEM is set, then android will automatically
        // trigger recreation of activity when uiMode/dark mode configuration is changed so that
        // day or night theme takes affect.
        AppCompatActivityUtils.setNightMode(this, NightMode.getAppNightMode().getName(), true);
    }

    private void setMargins() {
        RelativeLayout relativeLayout = findViewById(R.id.activity_termux_root_relative_layout);
        int marginHorizontal = mProperties.getTerminalMarginHorizontal();
        int marginVertical = mProperties.getTerminalMarginVertical();
        ViewUtils.setLayoutMarginsInDp(relativeLayout, marginHorizontal, marginVertical, marginHorizontal, marginVertical);
    }



    public void addTermuxActivityRootViewGlobalLayoutListener() {
        getTermuxActivityRootView().attachInsetsOrLayoutListener();
    }

    public void removeTermuxActivityRootViewGlobalLayoutListener() {
        if (getTermuxActivityRootView() != null)
            getTermuxActivityRootView().detachInsetsOrLayoutListener();
    }



    private void setTermuxTerminalViewAndClients() {
        // Set termux terminal view and session clients
        mTermuxTerminalSessionActivityClient = new TermuxTerminalSessionActivityClient(this);
        mTermuxTerminalViewClient = new TermuxTerminalViewClient(this, mTermuxTerminalSessionActivityClient);

        // Set termux terminal view
        mTerminalView = findViewById(R.id.terminal_view);
        mTerminalView.setTerminalViewClient(mTermuxTerminalViewClient);

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onCreate();

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onCreate();
    }

    private void setTermuxDrawerView() {
        ComposeView drawerComposeView = findViewById(R.id.left_drawer_compose_view);
        if (drawerComposeView == null) return;
        mDrawerStateHolder = new TermuxDrawerStateHolder();
        if (mPreferences != null) {
            mDrawerStateHolder.updateToolbarVisible(mPreferences.shouldShowTerminalToolbar());
        }
        TermuxDrawerHost.bind(drawerComposeView, mDrawerStateHolder, new TermuxDrawerCallbacks() {
            @Override
            public void onSelectSession(int index) {
                if (mTermuxService == null || mTermuxTerminalSessionActivityClient == null) return;
                com.termux.shared.termux.shell.command.runner.terminal.TermuxSession clicked = mTermuxService.getTermuxSession(index);
                if (clicked != null && clicked.getTerminalSession() != null) {
                    mTermuxTerminalSessionActivityClient.setCurrentSession(clicked.getTerminalSession());
                }
                getDrawer().closeDrawers();
            }

            @Override
            public void onRenameSession(int index) {
                if (mTermuxService == null || mTermuxTerminalSessionActivityClient == null) return;
                com.termux.shared.termux.shell.command.runner.terminal.TermuxSession selected = mTermuxService.getTermuxSession(index);
                if (selected != null && selected.getTerminalSession() != null) {
                    mTermuxTerminalSessionActivityClient.renameSession(selected.getTerminalSession());
                }
            }

            @Override
            public void onNewSession() {
                if (mTermuxTerminalSessionActivityClient != null) {
                    mTermuxTerminalSessionActivityClient.addNewSession(false, null);
                }
            }

            @Override
            public void onNewNamedSession() {
                showCreateNamedSessionDialog();
            }

            @Override
            public void onToggleKeyboard() {
                if (mTermuxTerminalViewClient != null) {
                    mTermuxTerminalViewClient.onToggleSoftKeyboardRequest();
                }
                getDrawer().closeDrawers();
            }

            @Override
            public void onToggleToolbar() {
                toggleTerminalToolbar();
            }

            @Override
            public void onOpenX11() {
                getDrawer().closeDrawers();
                ActivityUtils.startActivity(TermuxActivity.this, new Intent(TermuxActivity.this, com.termux.x11.MainActivity.class));
            }

            @Override
            public void onOpenX11Settings() {
                getDrawer().closeDrawers();
                ActivityUtils.startActivity(TermuxActivity.this, new Intent(TermuxActivity.this, com.termux.x11.LoriePreferences.class));
            }

            @Override
            public void onOpenSettings() {
                ActivityUtils.startActivity(TermuxActivity.this, new Intent(TermuxActivity.this, SettingsActivity.class));
            }
        });
    }

    public void showCreateNamedSessionDialog() {
        if (mTerminalDialogComposeView == null || mTermuxTerminalSessionActivityClient == null) return;
        TermuxTerminalDialogHost.showSessionNameDialog(
            mTerminalDialogComposeView,
            R.string.title_create_named_session,
            R.string.action_create_named_session_confirm,
            null,
            R.string.action_new_session_failsafe,
            text -> {
                mTermuxTerminalSessionActivityClient.addNewSession(false, text);
                return Unit.INSTANCE;
            },
            text -> {
                mTermuxTerminalSessionActivityClient.addNewSession(true, text);
                return Unit.INSTANCE;
            },
            () -> Unit.INSTANCE
        );
    }

    public void showRenameSessionDialog(@NonNull TerminalSession sessionToRename, @NonNull Runnable onRenamed) {
        if (mTerminalDialogComposeView == null) return;
        TermuxTerminalDialogHost.showSessionNameDialog(
            mTerminalDialogComposeView,
            R.string.title_rename_session,
            R.string.action_rename_session_confirm,
            sessionToRename.mSessionName,
            null,
            text -> {
                sessionToRename.mSessionName = text;
                if (mTermuxService != null) {
                    com.termux.shared.termux.shell.command.runner.terminal.TermuxSession termuxSession =
                        mTermuxService.getTermuxSessionForTerminalSession(sessionToRename);
                    if (termuxSession != null) {
                        termuxSession.getExecutionCommand().shellName = text;
                    }
                }
                onRenamed.run();
                return Unit.INSTANCE;
            },
            null,
            () -> Unit.INSTANCE
        );
    }

    public void scrollToSession(int index) {
        if (mDrawerStateHolder != null) {
            mDrawerStateHolder.requestScrollTo(index);
        }
    }



    private void setTerminalToolbarView(Bundle savedInstanceState) {
        mTermuxTerminalExtraKeys = new TermuxTerminalExtraKeys(this, mTerminalView,
            mTermuxTerminalViewClient, mTermuxTerminalSessionActivityClient);

        mTerminalToolbarComposeView = getTerminalToolbarComposeView();
        mToolbarStateHolder = new TermuxToolbarStateHolder();

        if (mPreferences.shouldShowTerminalToolbar()) {
            mTerminalToolbarComposeView.setVisibility(View.VISIBLE);
        }

        ViewGroup.LayoutParams layoutParams = mTerminalToolbarComposeView.getLayoutParams();
        mTerminalToolbarDefaultHeight = layoutParams.height;

        mToolbarStateHolder.updateMatrix(
            mTermuxTerminalExtraKeys.getExtraKeysInfo(),
            mProperties.shouldExtraKeysTextBeAllCaps());
        mTermuxTerminalExtraKeys.syncScrollLockButtonState();

        setTerminalToolbarHeight();

        if (savedInstanceState != null) {
            mToolbarStateHolder.restoreTextInput(savedInstanceState.getString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT));
            mToolbarStateHolder.restorePage(savedInstanceState.getInt(ARG_TERMINAL_TOOLBAR_PAGE, 0));
        }

        TermuxToolbarHost.bind(mTerminalToolbarComposeView, mToolbarStateHolder, new TermuxToolbarCallbacks() {
            @Override
            public void onExtraKeyClick(@NonNull ExtraKeyButton buttonInfo) {
                if (mTermuxTerminalExtraKeys != null) {
                    mTermuxTerminalExtraKeys.onExtraKeyClick(buttonInfo);
                }
            }

            @Override
            public boolean onSendText(@NonNull String text) {
                TerminalSession session = getCurrentSession();
                if (session == null) return false;
                if (session.isRunning()) {
                    String textToSend = text.isEmpty() ? "\r" : text;
                    session.write(textToSend);
                } else {
                    mTermuxTerminalSessionActivityClient.removeFinishedSession(session);
                }
                return true;
            }

            @Override
            public void onPageChanged(int page) {
                if (page == 0) {
                    if (mTerminalView != null) mTerminalView.requestFocus();
                } else if (mToolbarStateHolder != null) {
                    mToolbarStateHolder.requestTextInputFocus();
                }
            }

            @Override
            public void onTextInputFocusChanged(boolean focused) {
                // Focus state is mirrored on TermuxToolbarStateHolder.
            }
        });

        // apply extra keys fix if enabled in prefs
        if (mProperties.isUsingFullScreen() && mProperties.isUsingFullScreenWorkAround()) {
            FullScreenWorkAround.apply(this);
        }
    }

    private void setTerminalToolbarHeight() {
        final ComposeView terminalToolbarView = getTerminalToolbarComposeView();
        if (terminalToolbarView == null) return;

        ViewGroup.LayoutParams layoutParams = terminalToolbarView.getLayoutParams();
        layoutParams.height = Math.round(mTerminalToolbarDefaultHeight *
            (mTermuxTerminalExtraKeys.getExtraKeysInfo() == null ? 0 : mTermuxTerminalExtraKeys.getExtraKeysInfo().getMatrix().length) *
            mProperties.getTerminalToolbarHeightScaleFactor());
        terminalToolbarView.setLayoutParams(layoutParams);
    }

    public void toggleTerminalToolbar() {
        final ComposeView terminalToolbarView = getTerminalToolbarComposeView();
        if (terminalToolbarView == null) return;

        final boolean showNow = mPreferences.toogleShowTerminalToolbar();
        if (mDrawerStateHolder != null) {
            mDrawerStateHolder.updateToolbarVisible(showNow);
        }
        Logger.showToast(this, (showNow ? getString(R.string.msg_enabling_terminal_toolbar) : getString(R.string.msg_disabling_terminal_toolbar)), true);
        terminalToolbarView.setVisibility(showNow ? View.VISIBLE : View.GONE);
        if (showNow && isTerminalToolbarTextInputViewSelected() && mToolbarStateHolder != null) {
            // Focus the text input field if just revealed.
            mToolbarStateHolder.requestTextInputFocus();
        }
    }

    private void saveTerminalToolbarTextInput(Bundle savedInstanceState) {
        if (savedInstanceState == null || mToolbarStateHolder == null) return;

        String textInput = mToolbarStateHolder.getSavedTextInput();
        if (!textInput.isEmpty()) savedInstanceState.putString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT, textInput);
        savedInstanceState.putInt(ARG_TERMINAL_TOOLBAR_PAGE, mToolbarStateHolder.getCurrentPage());
    }

    public void finishActivityIfNotFinishing() {
        // prevent duplicate calls to finish() if called from multiple places
        if (!TermuxActivity.this.isFinishing()) {
            finish();
        }
    }

    /** Show a toast and dismiss the last one if still visible. */
    public void showToast(String text, boolean longDuration) {
        if (text == null || text.isEmpty()) return;
        if (mLastToast != null) mLastToast.cancel();
        mLastToast = Toast.makeText(TermuxActivity.this, text, longDuration ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT);
        mLastToast.setGravity(Gravity.TOP, 0, 0);
        mLastToast.show();
    }



    public void showTerminalContextMenu() {
        TerminalSession currentSession = getCurrentSession();
        if (currentSession == null || mTerminalView == null || mTerminalDialogComposeView == null) return;

        TerminalMenuConfig config = new TerminalMenuConfig(
            currentSession.getPid(),
            currentSession.isRunning(),
            !DataUtils.isNullOrEmpty(mTerminalView.getStoredSelectedText()),
            mTerminalView.isAutoFillEnabled(),
            mTerminalView.getKeepScreenOn()
        );

        TermuxTerminalDialogHost.showTerminalMenu(
            mTerminalDialogComposeView,
            config,
            action -> {
                TerminalSession session = getCurrentSession();
                switch (action) {
                    case SELECT_URL:
                        mTermuxTerminalViewClient.showUrlSelection();
                        break;
                    case SHARE_TRANSCRIPT:
                        mTermuxTerminalViewClient.shareSessionTranscript();
                        break;
                    case SHARE_SELECTED_TEXT:
                        mTermuxTerminalViewClient.shareSelectedText();
                        break;
                    case COPY_SELECTED_TEXT_SINGLE_LINE:
                        mTermuxTerminalViewClient.copySelectedTextAsSingleLine();
                        break;
                    case AUTOFILL_USERNAME:
                        mTerminalView.requestAutoFillUsername();
                        break;
                    case AUTOFILL_PASSWORD:
                        mTerminalView.requestAutoFillPassword();
                        break;
                    case RESET_TERMINAL:
                        onResetTerminalSession(session);
                        break;
                    case KILL_PROCESS:
                        showKillSessionDialog(session);
                        break;
                    case STYLING:
                        showStylingDialog();
                        break;
                    case HELP:
                        ActivityUtils.startActivity(this, new Intent(this, HelpActivity.class));
                        break;
                    case SETTINGS:
                        ActivityUtils.startActivity(this, new Intent(this, SettingsActivity.class));
                        break;
                    case REPORT_ISSUE:
                        mTermuxTerminalViewClient.reportIssueFromTranscript();
                        break;
                }
                return Unit.INSTANCE;
            },
            this::toggleKeepScreenOn,
            () -> Unit.INSTANCE,
            () -> {
                if (mTerminalView != null) mTerminalView.unsetStoredSelectedText();
                return Unit.INSTANCE;
            }
        );
    }

    /** Hook system menu to show modern Compose terminal menu instead. */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        showTerminalContextMenu();
        return false;
    }

    private void showKillSessionDialog(TerminalSession session) {
        if (session == null || mTerminalDialogComposeView == null) return;

        TermuxTerminalDialogHost.showKillSessionConfirmation(
            mTerminalDialogComposeView,
            session.getPid(),
            () -> {
                session.finishIfRunning();
                return Unit.INSTANCE;
            },
            () -> Unit.INSTANCE
        );
    }

    public void showMaxTerminalsDialog() {
        if (mTerminalDialogComposeView == null) return;
        TermuxTerminalDialogHost.showMaxTerminalsReached(
            mTerminalDialogComposeView,
            () -> Unit.INSTANCE
        );
    }

    public void showMultiLinePasteDialog(
        int lineCount,
        @NonNull String preview,
        boolean hasUnclosedQuote,
        @NonNull Runnable onPasteNormal,
        @NonNull Runnable onPasteAsSpaces
    ) {
        if (mTerminalDialogComposeView == null) return;
        TermuxTerminalDialogHost.showMultiLinePaste(
            mTerminalDialogComposeView,
            lineCount,
            preview,
            hasUnclosedQuote,
            () -> {
                onPasteNormal.run();
                return Unit.INSTANCE;
            },
            () -> {
                onPasteAsSpaces.run();
                return Unit.INSTANCE;
            },
            () -> Unit.INSTANCE
        );
    }

    private void onResetTerminalSession(TerminalSession session) {
        if (session != null) {
            session.reset();
            showToast(getResources().getString(R.string.msg_terminal_reset), true);

            if (mTermuxTerminalSessionActivityClient != null)
                mTermuxTerminalSessionActivityClient.onResetTerminalSession();
        }
    }

    private void showStylingDialog() {
        Intent stylingIntent = new Intent();
        stylingIntent.setClassName(TermuxConstants.TERMUX_STYLING_PACKAGE_NAME, TermuxConstants.TERMUX_STYLING_APP.TERMUX_STYLING_ACTIVITY_NAME);
        try {
            startActivity(stylingIntent);
        } catch (ActivityNotFoundException | IllegalArgumentException e) {
            // The startActivity() call is not documented to throw IllegalArgumentException.
            // However, crash reporting shows that it sometimes does, so catch it here.
            if (mTerminalDialogComposeView == null) return;
            TermuxTerminalDialogHost.showStylingNotInstalled(
                mTerminalDialogComposeView,
                () -> {
                    ActivityUtils.startActivity(this, new Intent(Intent.ACTION_VIEW, Uri.parse(TermuxConstants.TERMUX_STYLING_FDROID_PACKAGE_URL)));
                    return Unit.INSTANCE;
                },
                () -> Unit.INSTANCE
            );
        }
    }

    public void showUrlSelectionDialog(@NonNull List<String> urls) {
        if (mTerminalDialogComposeView == null) return;
        TermuxTerminalDialogHost.showUrlSelection(
            mTerminalDialogComposeView,
            urls,
            url -> {
                ShareUtils.copyTextToClipboard(
                    this,
                    url,
                    getString(R.string.msg_select_url_copied_to_clipboard)
                );
                return Unit.INSTANCE;
            },
            url -> {
                if (TermuxWebViewHelper.isHttpOrHttpsUrl(url)) {
                    ActivityUtils.startActivity(this, TermuxWebViewerActivity.createIntent(this, url, url));
                } else {
                    ShareUtils.openUrl(this, url);
                }
                return Unit.INSTANCE;
            },
            () -> Unit.INSTANCE
        );
    }

    public void showReportIssueConfirmationDialog(Runnable onIncludeDebug, Runnable onExcludeDebug) {
        if (mTerminalDialogComposeView == null) return;
        TermuxTerminalDialogHost.showReportIssueConfirmation(
            mTerminalDialogComposeView,
            () -> {
                if (onIncludeDebug != null) onIncludeDebug.run();
                return Unit.INSTANCE;
            },
            () -> {
                if (onExcludeDebug != null) onExcludeDebug.run();
                return Unit.INSTANCE;
            },
            () -> Unit.INSTANCE
        );
    }
    private boolean toggleKeepScreenOn() {
        boolean nextState = !mTerminalView.getKeepScreenOn();
        mTerminalView.setKeepScreenOn(nextState);
        mPreferences.setKeepScreenOn(nextState);
        return nextState;
    }



    /**
     * For processes to access primary external storage (/sdcard, /storage/emulated/0, ~/storage/shared),
     * termux needs to be granted legacy WRITE_EXTERNAL_STORAGE or MANAGE_EXTERNAL_STORAGE permissions
     * if targeting targetSdkVersion 30 (android 11) and running on sdk 30 (android 11) and higher.
     */
    public void requestStoragePermission(boolean isPermissionCallback) {
        final WeakReference<TermuxActivity> activityRef = new WeakReference<>(this);
        final Context appContext = getApplicationContext();
        final int requestCode = isPermissionCallback ? -1 : PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION;

        new Thread(() -> {
            TermuxActivity activity = activityRef.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }

            boolean prioritizeManage = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
            boolean checkLegacy = !prioritizeManage && PermissionUtils.isLegacyExternalStoragePossible(activity);

            // If permission is already granted, then also setup storage symlinks.
            if (PermissionUtils.checkStoragePermission(activity, checkLegacy)) {
                if (isPermissionCallback) {
                    Logger.logInfoAndShowToast(appContext, LOG_TAG,
                        activity.getString(com.termux.shared.R.string.msg_storage_permission_granted_on_request));
                }
                activity = null;
                TermuxInstaller.setupStorageSymlinks(appContext);
            } else if (isPermissionCallback) {
                Logger.logInfoAndShowToast(appContext, LOG_TAG,
                    activity.getString(com.termux.shared.R.string.msg_storage_permission_not_granted_on_request));
            } else {
                final TermuxActivity targetActivity = activity;
                targetActivity.runOnUiThread(() -> {
                    if (targetActivity.isFinishing() || targetActivity.isDestroyed()) return;
                    PermissionUtils.checkAndRequestLegacyOrManageExternalStoragePermission(
                        targetActivity, requestCode, true, true, targetActivity.mManageStoragePermissionLauncher);
                });
            }
        }, "TermuxStoragePermission").start();
    }

    /** Request the microphone permission so processes (e.g. voice dictation tools) can record audio. */
    public void requestMicrophonePermission() {
        if (PermissionUtils.checkMicrophonePermission(this)) {
            Toast.makeText(this, com.termux.shared.R.string.msg_microphone_permission_already_granted, Toast.LENGTH_SHORT).show();
            return;
        }
        PermissionUtils.requestMicrophonePermission(this, PermissionUtils.REQUEST_GRANT_MICROPHONE_PERMISSION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        Logger.logVerbose(LOG_TAG, "onRequestPermissionsResult: requestCode: " + requestCode + ", permissions: "  + Arrays.toString(permissions) + ", grantResults: "  + Arrays.toString(grantResults));
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true);
        } else if (requestCode == PermissionUtils.REQUEST_GRANT_MICROPHONE_PERMISSION) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, granted
                ? com.termux.shared.R.string.msg_microphone_permission_granted_on_request
                : com.termux.shared.R.string.msg_microphone_permission_not_granted_on_request, Toast.LENGTH_SHORT).show();
        }
    }



    public int getNavBarHeight() {
        return mNavBarHeight;
    }

    public TermuxActivityRootView getTermuxActivityRootView() {
        return mTermuxActivityRootView;
    }

    public View getTermuxActivityBottomSpaceView() {
        return mTermuxActivityBottomSpaceView;
    }

    public TermuxToolbarStateHolder getToolbarStateHolder() {
        return mToolbarStateHolder;
    }

    public TermuxTerminalExtraKeys getTermuxTerminalExtraKeys() {
        return mTermuxTerminalExtraKeys;
    }

    public DrawerLayout getDrawer() {
        return (DrawerLayout) findViewById(R.id.drawer_layout);
    }


    public ComposeView getTerminalToolbarComposeView() {
        return findViewById(R.id.terminal_toolbar_compose_view);
    }

    public float getTerminalToolbarDefaultHeight() {
        return mTerminalToolbarDefaultHeight;
    }

    public boolean isTerminalViewSelected() {
        return mToolbarStateHolder == null || mToolbarStateHolder.getCurrentPage() == 0;
    }

    public boolean isTerminalToolbarTextInputViewSelected() {
        return mToolbarStateHolder != null && mToolbarStateHolder.getCurrentPage() == 1;
    }


    public void termuxSessionListNotifyUpdated() {
        if (mDrawerStateHolder == null || mTermuxService == null) return;
        List<com.termux.shared.termux.shell.command.runner.terminal.TermuxSession> termuxSessions = mTermuxService.getTermuxSessions();
        TerminalSession currentSession = getCurrentSession();
        List<DrawerSessionItem> items = new ArrayList<>(termuxSessions.size());
        for (int i = 0; i < termuxSessions.size(); i++) {
            com.termux.shared.termux.shell.command.runner.terminal.TermuxSession wrapper = termuxSessions.get(i);
            if (wrapper == null) continue;
            TerminalSession session = wrapper.getTerminalSession();
            if (session == null) continue;
            String handle = session.mHandle != null ? session.mHandle : String.valueOf(i);
            String name = session.mSessionName != null ? session.mSessionName : "";
            String title = session.getTitle() != null ? session.getTitle() : "";
            items.add(new DrawerSessionItem(
                handle,
                i,
                name,
                title,
                session == currentSession,
                session.isRunning(),
                session.getExitStatus()
            ));
        }
        mDrawerStateHolder.updateSessions(items);
    }

    public boolean isVisible() {
        return mIsVisible;
    }

    public boolean isOnResumeAfterOnCreate() {
        return mIsOnResumeAfterOnCreate;
    }

    public boolean isActivityRecreated() {
        return mIsActivityRecreated;
    }



    public TermuxService getTermuxService() {
        return mTermuxService;
    }

    public TerminalView getTerminalView() {
        return mTerminalView;
    }

    public TermuxTerminalViewClient getTermuxTerminalViewClient() {
        return mTermuxTerminalViewClient;
    }

    public TermuxTerminalSessionActivityClient getTermuxTerminalSessionClient() {
        return mTermuxTerminalSessionActivityClient;
    }

    @Nullable
    public TerminalSession getCurrentSession() {
        if (mTerminalView != null)
            return mTerminalView.getCurrentSession();
        else
            return null;
    }

    public TermuxAppSharedPreferences getPreferences() {
        return mPreferences;
    }

    public TermuxAppSharedProperties getProperties() {
        return mProperties;
    }




    public static void updateTermuxActivityStyling(Context context, boolean recreateActivity) {
        // Make sure that terminal styling is always applied.
        Intent stylingIntent = new Intent(TERMUX_ACTIVITY.ACTION_RELOAD_STYLE);
        stylingIntent.putExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, recreateActivity);
        context.sendBroadcast(stylingIntent);
    }

    private void registerTermuxActivityBroadcastReceiver() {
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_NOTIFY_APP_CRASH);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_RELOAD_STYLE);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_REQUEST_MICROPHONE_PERMISSION);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(mTermuxActivityBroadcastReceiver, intentFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(mTermuxActivityBroadcastReceiver, intentFilter);
        }
    }

    private void unregisterTermuxActivityBroadcastReceiver() {
        unregisterReceiver(mTermuxActivityBroadcastReceiver);
    }

    @SuppressWarnings("deprecation")
    private void fixTermuxActivityBroadcastReceiverIntent(Intent intent) {
        if (intent == null) return;

        String extraReloadStyle = intent.getStringExtra(TERMUX_ACTIVITY.EXTRA_RELOAD_STYLE);
        if ("storage".equals(extraReloadStyle)) {
            intent.removeExtra(TERMUX_ACTIVITY.EXTRA_RELOAD_STYLE);
            intent.setAction(TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS);
        }
    }

    class TermuxActivityBroadcastReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;

            if (mIsVisible) {
                fixTermuxActivityBroadcastReceiverIntent(intent);

                switch (intent.getAction()) {
                    case TERMUX_ACTIVITY.ACTION_NOTIFY_APP_CRASH:
                        Logger.logDebug(LOG_TAG, "Received intent to notify app crash");
                        TermuxCrashUtils.notifyAppCrashFromCrashLogFile(context, LOG_TAG);
                        return;
                    case TERMUX_ACTIVITY.ACTION_RELOAD_STYLE:
                        Logger.logDebug(LOG_TAG, "Received intent to reload styling");
                        reloadActivityStyling(intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, true));
                        return;
                    case TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS:
                        Logger.logDebug(LOG_TAG, "Received intent to request storage permissions");
                        requestStoragePermission(false);
                        return;
                    case TERMUX_ACTIVITY.ACTION_REQUEST_MICROPHONE_PERMISSION:
                        requestMicrophonePermission();
                        return;
                    default:
                }
            }
        }
    }

    private void reloadActivityStyling(boolean recreateActivity) {
        if (mProperties != null) {
            reloadProperties();

            if (mToolbarStateHolder != null && mTermuxTerminalExtraKeys != null) {
                mToolbarStateHolder.updateMatrix(
                    mTermuxTerminalExtraKeys.getExtraKeysInfo(),
                    mProperties.shouldExtraKeysTextBeAllCaps());
                mTermuxTerminalExtraKeys.syncScrollLockButtonState();
            }

            // Update NightMode.APP_NIGHT_MODE
            TermuxThemeUtils.setAppNightMode(mProperties.getNightMode());
        }

        setMargins();
        setTerminalToolbarHeight();

        FileReceiverActivity.updateFileReceiverActivityComponentsState(this);

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onReloadActivityStyling();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onReloadActivityStyling();

        // To change the activity and drawer theme, activity needs to be recreated.
        // It will destroy the activity, including all stored variables and views, and onCreate()
        // will be called again. Extra keys input text, terminal sessions and transcripts will be preserved.
        if (recreateActivity) {
            Logger.logDebug(LOG_TAG, "Recreating activity");
            TermuxActivity.this.recreate();
        }
    }



    public static void startTermuxActivity(@NonNull final Context context) {
        ActivityUtils.startActivity(context, newInstance(context));
    }

    public static Intent newInstance(@NonNull final Context context) {
        Intent intent = new Intent(context, TermuxActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

}
