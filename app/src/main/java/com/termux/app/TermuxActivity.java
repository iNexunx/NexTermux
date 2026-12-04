package com.termux.app;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.view.ContextMenu;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.R;
import com.termux.app.api.file.FileReceiverActivity;
import com.termux.app.terminal.TermuxActivityRootView;
import com.termux.app.terminal.TermuxTerminalSessionActivityClient;
import com.termux.app.terminal.io.TermuxTerminalExtraKeys;
import com.termux.shared.activities.ReportActivity;
import com.termux.shared.activity.ActivityUtils;
import com.termux.shared.activity.media.AppCompatActivityUtils;
import com.termux.shared.data.IntentUtils;
import com.termux.shared.android.PermissionUtils;
import com.termux.shared.data.DataUtils;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_ACTIVITY;
import com.termux.app.activities.HelpActivity;
import com.termux.app.activities.SettingsActivity;
import com.termux.shared.termux.crash.TermuxCrashUtils;
import com.termux.shared.termux.settings.preferences.TermuxAppSharedPreferences;
import com.termux.app.theme.M3ThemeHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.termux.app.terminal.TermuxSessionsListViewController;
import com.termux.app.terminal.io.TerminalToolbarViewPager;
import com.termux.app.terminal.TermuxTerminalViewClient;
import com.termux.shared.termux.extrakeys.ExtraKeysView;
import com.termux.shared.termux.interact.TextInputDialogUtils;
import com.termux.shared.logger.Logger;
import com.termux.shared.termux.TermuxUtils;
import com.termux.shared.termux.settings.properties.TermuxAppSharedProperties;
import com.termux.shared.termux.theme.TermuxThemeUtils;
import com.termux.shared.theme.NightMode;
import com.termux.shared.view.ViewUtils;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.viewpager.widget.ViewPager;

import java.util.Arrays;
import java.util.List;
import com.termux.shared.termux.shell.command.runner.terminal.TermuxSession;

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
public final class TermuxActivity extends AppCompatActivity implements ServiceConnection, M3ThemeHelper.M3ThemeAware {

    private static final String M3_INSTALL_SESSION_PREFIX = "NexTermux:install:";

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
     * The terminal extra keys view.
     */
    ExtraKeysView mExtraKeysView;

    /**
     * The client for the {@link #mExtraKeysView}.
     */
    TermuxTerminalExtraKeys mTermuxTerminalExtraKeys;

    /**
     * The termux sessions list controller.
     */
    TermuxSessionsListViewController mTermuxSessionListViewController;

    /**
     * The {@link TermuxActivity} broadcast receiver for various things like terminal style configuration changes.
     */
    private final BroadcastReceiver mTermuxActivityBroadcastReceiver = new TermuxActivityBroadcastReceiver();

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


    private String mAppliedM3Accent;
    private String mAppliedM3Mode;
    private String mAppliedM3Language;
    private boolean mTermuxActivityBroadcastReceiverRegistered;

    private static final String ARG_TERMINAL_TOOLBAR_TEXT_INPUT = "terminal_toolbar_text_input";
    private static final String ARG_ACTIVITY_RECREATED = "activity_recreated";

    private static final int REQUEST_FIRST_RUN_ALL_FILES = 9001;
    private static final int REQUEST_FIRST_RUN_BATTERY = 9002;
    private static final String PREF_FIRST_RUN_ALL_FILES_REQUESTED = "m3_first_run_all_files_requested";
    private static final String PREF_FIRST_RUN_ALL_FILES_FINISHED = "m3_first_run_all_files_finished";
    private static final String PREF_FIRST_RUN_BATTERY_REQUESTED = "m3_first_run_battery_requested";

    private static final String LOG_TAG = "TermuxActivity";

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        super.attachBaseContext(com.termux.app.theme.M3ThemeHelper.wrapContext(newBase));
    }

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

        M3ThemeHelper.syncSystemNightMode(this);
        android.content.SharedPreferences m3p = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        mAppliedM3Accent = m3p.getString(M3ThemeHelper.PREF_ACCENT, "default");
        mAppliedM3Mode = m3p.getString(M3ThemeHelper.PREF_MODE, "system");
        mAppliedM3Language = m3p.getString(M3ThemeHelper.PREF_LANGUAGE, "system");
        setActivityTheme();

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
        mTermuxActivityRootView.setOnApplyWindowInsetsListener(new TermuxActivityRootView.WindowInsetsListener());

        View content = findViewById(android.R.id.content);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
            androidx.core.graphics.Insets sys = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
            mNavBarHeight = Math.max(sys.bottom, ime.bottom);
            // Left/right handled per-view; bottom handled by TermuxActivityRootView bottom space + IME.
            v.setPadding(0, 0, 0, 0);
            return insets;
        });
        View drawerLayout = findViewById(R.id.drawer_layout);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(drawerLayout, (v, insets) -> {
            androidx.core.graphics.Insets sys = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, 0, 0, 0);
            View terminalContent = findViewById(R.id.terminal_content_container);
            if (terminalContent != null) terminalContent.setPadding(0, sys.top, 0, 0);
            boolean rtl = getResources().getConfiguration().getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL;
            int startInset = rtl ? sys.right : sys.left;
            int endInset = rtl ? sys.left : sys.right;
            View leftDrawer = findViewById(R.id.left_drawer);
            if (leftDrawer != null) {
                int d = (int) (12 * getResources().getDisplayMetrics().density);
                android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) leftDrawer.getLayoutParams();
                lp.topMargin = sys.top + d;
                lp.bottomMargin = sys.bottom + d;
                lp.setMarginStart(startInset + d);
                lp.setMarginEnd(d);
                leftDrawer.setLayoutParams(lp);
            }
            View toolbarContainer = findViewById(R.id.terminal_toolbar_container);
            if (toolbarContainer != null) {
                android.view.ViewGroup.MarginLayoutParams mlp = (android.view.ViewGroup.MarginLayoutParams) toolbarContainer.getLayoutParams();
                int base = (int) (8 * getResources().getDisplayMetrics().density);
                mlp.setMarginStart(base + startInset);
                mlp.setMarginEnd(base + endInset);
                mlp.bottomMargin = base;
                toolbarContainer.setLayoutParams(mlp);
                toolbarContainer.setPadding(0, 0, 0, 0);
            }
            return insets;
        });

        if (mProperties.isUsingFullScreen()) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }

        setTermuxTerminalViewAndClients();

        setTerminalToolbarView(savedInstanceState);

        setSettingsButtonView();

        setNewSessionButtonView();

        setToggleKeyboardView();

        setDrawerButtons();
        setPackageManagerButtonView();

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

        registerTermuxActivityBroadcastReceiver();
    }

    @Override
    public void onStart() {
        super.onStart();

        Logger.logDebug(LOG_TAG, "onStart");

        if (mIsInvalidState) return;

        mIsVisible = true;

        if (mPreferences.isTerminalMarginAdjustmentEnabled())
            addTermuxActivityRootViewGlobalLayoutListener();

        if (M3ThemeHelper.syncSystemNightMode(this)) {
            mAppliedM3Mode = null;
            applyM3ThemeIfChanged(true);
        } else applyM3ThemeIfChanged(false);
        applyTerminalToolbarStyling();
        com.termux.app.theme.M3ColorUtils.refreshTerminalColorScheme(this);
        reloadTerminalStyling();

        if (mTermuxTerminalSessionActivityClient != null)
            mTermuxTerminalSessionActivityClient.onStart();

        if (mTermuxTerminalViewClient != null)
            mTermuxTerminalViewClient.onStart();

        if (mTermuxService != null) try { mTermuxService.updateNotificationFromActivity(); } catch (Throwable ignored) {}
    }

    @Override
    public void onResume() {
        super.onResume();

        Logger.logVerbose(LOG_TAG, "onResume");

        if (mIsInvalidState) return;

        // Ensure language/accent/mode changes apply when returning from settings.
        applyM3ThemeIfChanged(false);
        if (mTermuxService != null) try { mTermuxService.updateNotificationFromActivity(); } catch (Throwable ignored) {}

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
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (mIsInvalidState) return;
        if (M3ThemeHelper.syncSystemNightMode(this)) {
            mAppliedM3Mode = null;
            applyM3ThemeIfChanged(true);
            return;
        }
        applyM3ThemeIfChanged(false);
        if (mTermuxTerminalViewClient != null) mTermuxTerminalViewClient.onReloadActivityStyling();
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

        getDrawer().closeDrawers();
    }

    @Override
    public void onDestroy() {
        if (mTermuxActivityBroadcastReceiverRegistered) {
            try { unregisterReceiver(mTermuxActivityBroadcastReceiver); } catch (Throwable ignored) {}
            mTermuxActivityBroadcastReceiverRegistered = false;
        }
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

        setTermuxSessionsListView();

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
                        requestFirstRunPermissionsIfNeeded();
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
                requestFirstRunPermissionsIfNeeded();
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
        // Material 3 controls theme mode/accent; keep Termux NightMode in sync for compat.
        M3ThemeHelper.apply(this);
    }

    private void setMargins() {
        RelativeLayout relativeLayout = findViewById(R.id.activity_termux_root_relative_layout);
        int marginHorizontal = mProperties.getTerminalMarginHorizontal();
        int marginVertical = mProperties.getTerminalMarginVertical();
        ViewUtils.setLayoutMarginsInDp(relativeLayout, marginHorizontal, marginVertical, marginHorizontal, marginVertical);
    }



    public void addTermuxActivityRootViewGlobalLayoutListener() {
        getTermuxActivityRootView().getViewTreeObserver().addOnGlobalLayoutListener(getTermuxActivityRootView());
    }

    public void removeTermuxActivityRootViewGlobalLayoutListener() {
        if (getTermuxActivityRootView() != null)
            getTermuxActivityRootView().getViewTreeObserver().removeOnGlobalLayoutListener(getTermuxActivityRootView());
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

    private void setTermuxSessionsListView() {
        ListView termuxSessionsListView = findViewById(R.id.terminal_sessions_list);
        mTermuxSessionListViewController = new TermuxSessionsListViewController(this, mTermuxService.getTermuxSessions());
        termuxSessionsListView.setAdapter(mTermuxSessionListViewController);
        termuxSessionsListView.setOnItemClickListener(mTermuxSessionListViewController);
        termuxSessionsListView.setOnItemLongClickListener(mTermuxSessionListViewController);
    }



    private void setTerminalToolbarView(Bundle savedInstanceState) {
        mTermuxTerminalExtraKeys = new TermuxTerminalExtraKeys(this, mTerminalView,
            mTermuxTerminalViewClient, mTermuxTerminalSessionActivityClient);

        final ViewPager terminalToolbarViewPager = getTerminalToolbarViewPager();
        View toolbarContainer = findViewById(R.id.terminal_toolbar_container);
        if (mPreferences.shouldShowTerminalToolbar() && toolbarContainer != null) toolbarContainer.setVisibility(View.VISIBLE);

        ViewGroup.LayoutParams layoutParams = terminalToolbarViewPager.getLayoutParams();
        mTerminalToolbarDefaultHeight = layoutParams.height;

        setTerminalToolbarHeight();
        applyTerminalToolbarStyling();

        String savedTextInput = null;
        if (savedInstanceState != null)
            savedTextInput = savedInstanceState.getString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT);

        terminalToolbarViewPager.setAdapter(new TerminalToolbarViewPager.PageAdapter(this, savedTextInput));
        terminalToolbarViewPager.addOnPageChangeListener(new TerminalToolbarViewPager.OnPageChangeListener(this, terminalToolbarViewPager));
    }

    private void setTerminalToolbarHeight() {
        final ViewPager terminalToolbarViewPager = getTerminalToolbarViewPager();
        if (terminalToolbarViewPager == null) return;

        ViewGroup.LayoutParams layoutParams = terminalToolbarViewPager.getLayoutParams();
        layoutParams.height = Math.round(mTerminalToolbarDefaultHeight *
            (mTermuxTerminalExtraKeys.getExtraKeysInfo() == null ? 0 : mTermuxTerminalExtraKeys.getExtraKeysInfo().getMatrix().length) *
            mProperties.getTerminalToolbarHeightScaleFactor());
        terminalToolbarViewPager.setLayoutParams(layoutParams);
    }

    public void toggleTerminalToolbar() {
        View toolbarContainer = findViewById(R.id.terminal_toolbar_container);
        if (toolbarContainer == null) return;

        final boolean showNow = mPreferences.toogleShowTerminalToolbar();
        Logger.showToast(this, (showNow ? getString(R.string.msg_enabling_terminal_toolbar) : getString(R.string.msg_disabling_terminal_toolbar)), true);
        toolbarContainer.setVisibility(showNow ? View.VISIBLE : View.GONE);
        if (showNow && isTerminalToolbarTextInputViewSelected()) {
            View v = findViewById(R.id.terminal_toolbar_text_input);
            if (v != null) v.requestFocus();
        }
    }

    public void applyTerminalToolbarStyling() {
        View toolbarContainer = findViewById(R.id.terminal_toolbar_container);
        final ViewPager terminalToolbarViewPager = getTerminalToolbarViewPager();
        if (toolbarContainer == null || terminalToolbarViewPager == null) return;
        com.google.android.material.card.MaterialCardView card = (com.google.android.material.card.MaterialCardView) toolbarContainer;
        card.setRadius(dp(28));
        card.setCardElevation(0);
        card.setStrokeColor(com.termux.shared.theme.ThemeUtils.getSystemAttrColor(this, com.google.android.material.R.attr.colorPrimary, 0xFF6750A4));
        card.setStrokeWidth(dp(2));
        setTerminalToolbarHeight();
        androidx.core.view.ViewCompat.requestApplyInsets(findViewById(R.id.drawer_layout));
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density); }

    private void saveTerminalToolbarTextInput(Bundle savedInstanceState) {
        if (savedInstanceState == null) return;

        final EditText textInputView = findViewById(R.id.terminal_toolbar_text_input);
        if (textInputView != null) {
            String textInput = textInputView.getText().toString();
            if (!textInput.isEmpty()) savedInstanceState.putString(ARG_TERMINAL_TOOLBAR_TEXT_INPUT, textInput);
        }
    }



    private void setSettingsButtonView() {
        ImageButton settingsButton = findViewById(R.id.settings_button);
        settingsButton.setOnClickListener(v -> {
            ActivityUtils.startActivity(this, new Intent(this, SettingsActivity.class));
        });
    }

    private void setNewSessionButtonView() {
        View newSessionButton = findViewById(R.id.new_session_button);
        newSessionButton.setOnClickListener(v -> mTermuxTerminalSessionActivityClient.addNewSession(false, null));
        newSessionButton.setOnLongClickListener(v -> {
            showNamedSessionDialog();
            return true;
        });
    }

    private void addM3DialogAction(LinearLayout items, int iconRes, String text, Runnable action) {
        addContextMenuItem(items, iconRes, text, true, false, false, action);
    }

    private void makeM3DialogMovableResizable(androidx.appcompat.app.AlertDialog dialog, View dragHandle, View content) {
        try { com.termux.shared.view.M3DialogUtils.makeMovableResizable(dialog, dragHandle); } catch (Throwable ignored) {}
    }

    private void showNamedSessionDialog() {
        View content = getLayoutInflater().inflate(R.layout.m3_context_menu, null, false);
        LinearLayout items = content.findViewById(R.id.m3_context_menu_items);

        com.google.android.material.textview.MaterialTextView title = new com.google.android.material.textview.MaterialTextView(this);
        title.setText(R.string.title_create_named_session);
        title.setTextAppearance(this, com.google.android.material.R.style.TextAppearance_MaterialComponents_Headline6);
        title.setTextColor(com.termux.shared.theme.ThemeUtils.getSystemAttrColor(this, R.attr.colorOnSurface, 0xFF222222));
        int p4 = dp(4), p12 = dp(12);
        title.setPadding(p4, p4, p4, p12);
        items.addView(title);

        com.google.android.material.textfield.TextInputLayout inputLayout = new com.google.android.material.textfield.TextInputLayout(this, null, R.style.Widget_Termux_M3_TextInput);
        inputLayout.setHint(getString(R.string.title_create_named_session));
        inputLayout.setBoxCornerRadii(dp(28),dp(28),dp(28),dp(28));
        com.google.android.material.textfield.TextInputEditText input = new com.google.android.material.textfield.TextInputEditText(inputLayout.getContext());
        input.setSingleLine(true);
        inputLayout.addView(input);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.bottomMargin = dp(8);
        inputLayout.setLayoutParams(ilp);
        items.addView(inputLayout);

        androidx.appcompat.app.AlertDialog[] dlg = new androidx.appcompat.app.AlertDialog[1];
        addM3DialogAction(items, R.drawable.ic_m3_new_session, getString(R.string.action_create_named_session_confirm), () -> { mTermuxTerminalSessionActivityClient.addNewSession(false, String.valueOf(input.getText())); if (dlg[0]!=null) dlg[0].dismiss(); });
        addM3DialogAction(items, R.drawable.ic_m3_terminal, getString(R.string.action_new_session_failsafe), () -> { mTermuxTerminalSessionActivityClient.addNewSession(true, String.valueOf(input.getText())); if (dlg[0]!=null) dlg[0].dismiss(); });
        addM3DialogAction(items, R.drawable.ic_m3_close, getString(android.R.string.cancel), () -> { if (dlg[0]!=null) dlg[0].dismiss(); });

        dlg[0] = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setView(content).create();
        try { com.termux.shared.view.M3DialogUtils.applyM3Window(dlg[0], false); } catch (Throwable ignored) {}
        dlg[0].show();
        makeM3DialogMovableResizable(dlg[0], title, content);
    }

    private void setToggleKeyboardView() {
        findViewById(R.id.toggle_keyboard_button).setOnClickListener(v -> {
            mTermuxTerminalViewClient.onToggleSoftKeyboardRequest();
            getDrawer().closeDrawers();
        });

        findViewById(R.id.toggle_keyboard_button).setOnLongClickListener(v -> {
            toggleTerminalToolbar();
            return true;
        });
    }

    private void setDrawerButtons() {
        android.widget.ImageButton colorButton = findViewById(R.id.drawer_color_button);
        if (colorButton != null) {
            colorButton.setOnClickListener(v -> {
                android.content.Intent i = new android.content.Intent(this, SettingsActivity.class);
                i.putExtra("m3_open_appearance", true);
                startActivity(i);
            });
        }
    }

    private void setPackageManagerButtonView() {
        android.widget.ImageButton b = findViewById(R.id.package_manager_button);
        if (b != null) b.setOnClickListener(v -> showPackageManagerDialog());
    }

    public void refreshSessionStrip() {
        View container = findViewById(R.id.session_strip_container);
        LinearLayout strip = findViewById(R.id.session_strip);
        if (container == null || strip == null) return;
        if (mTermuxService == null) { container.setVisibility(View.GONE); return; }
        java.util.List<com.termux.shared.termux.shell.command.runner.terminal.TermuxSession> sessions = mTermuxService.getTermuxSessions();
        if (sessions.isEmpty()) { strip.removeAllViews(); container.setVisibility(View.GONE); return; }
        container.setVisibility(View.VISIBLE);
        TerminalSession current = getCurrentSession();
        int pipW = getSessionPipWidthPx(sessions.size());
        int pipH = dp(56), gap = dp(4);

        for (int i = strip.getChildCount() - 1; i >= 0; i--) {
            View child = strip.getChildAt(i);
            TerminalSession tag = (child instanceof LinearLayout) ? (TerminalSession) child.getTag() : null;
            boolean exists = false;
            for (com.termux.shared.termux.shell.command.runner.terminal.TermuxSession termuxSession : sessions) {
                if (termuxSession.getTerminalSession() == tag) { exists = true; break; }
            }
            if (!exists) strip.removeViewAt(i);
        }

        for (int i = 0; i < sessions.size(); i++) {
            TerminalSession session = sessions.get(i).getTerminalSession();
            LinearLayout wrapper = findSessionStripWrapper(strip, session);
            if (wrapper == null) {
                wrapper = createSessionStripWrapper(session, pipW, pipH, gap);
                strip.addView(wrapper, i);
            } else if (strip.indexOfChild(wrapper) != i) {
                strip.removeView(wrapper);
                strip.addView(wrapper, i);
            }
            updateSessionStripWrapper(wrapper, session, i, current);
        }
    }

    private LinearLayout findSessionStripWrapper(LinearLayout strip, TerminalSession session) {
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            if (child instanceof LinearLayout && child.getTag() == session) return (LinearLayout) child;
        }
        return null;
    }

    private int getSessionPipWidthPx(int sessionCount) {
        int count = Math.max(1, sessionCount);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int containerSideMargins = dp(16); // session_strip_container start+end margins
        int stripPadding = dp(12); // start(8)+end(4)
        int gap = dp(8);
        int available = Math.max(dp(72), screenWidth - containerSideMargins - stripPadding - (gap * Math.max(0, count - 1)));
        int fit = available / count;
        int min = dp(84);
        int max = dp(124);
        if (count <= 3) return Math.min(max, Math.max(min, fit));
        return Math.max(min, Math.min(max, fit));
    }

    private LinearLayout createSessionStripWrapper(TerminalSession session, int pipW, int pipH, int gap) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setTag(session);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(pipW, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.setMarginEnd(dp(8));
        wrapper.setLayoutParams(wlp);

        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lrp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lrp.bottomMargin = gap;
        labelRow.setLayoutParams(lrp);

        com.google.android.material.textview.MaterialTextView badge = new com.google.android.material.textview.MaterialTextView(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(30), dp(30));
        bp.gravity = Gravity.CENTER;
        badge.setLayoutParams(bp);
        badge.setBackgroundResource(R.drawable.m3_session_badge);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(com.termux.shared.theme.ThemeUtils.getSystemAttrColor(this, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF));
        badge.setTextSize(10f);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
        labelRow.addView(badge);

        com.google.android.material.textview.MaterialTextView nameLabel = new com.google.android.material.textview.MaterialTextView(this);
        nameLabel.setTag("name");
        nameLabel.setTextSize(11f);
        nameLabel.setMaxLines(1);
        nameLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameLabel.setTextColor(com.termux.shared.theme.ThemeUtils.getSystemAttrColor(this, com.google.android.material.R.attr.colorOnSurface, 0xFF222222));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMarginStart(dp(4));
        nameLabel.setLayoutParams(nlp);
        labelRow.addView(nameLabel);
        wrapper.addView(labelRow);

        com.termux.app.terminal.MiniTerminalPipView pip = new com.termux.app.terminal.MiniTerminalPipView(this);
        pip.setLayoutParams(new LinearLayout.LayoutParams(pipW, pipH));
        wrapper.addView(pip);

        wrapper.setOnClickListener(v -> {
            Object tag = v.getTag();
            if (tag instanceof TerminalSession && mTermuxTerminalSessionActivityClient != null)
                mTermuxTerminalSessionActivityClient.setCurrentSession((TerminalSession) tag);
            getDrawer().closeDrawers();
        });
        wrapper.setOnLongClickListener(v -> {
            Object tag = v.getTag();
            if (tag instanceof TerminalSession) showSessionContextMenu((TerminalSession) tag);
            return true;
        });
        return wrapper;
    }

    private void updateSessionStripWrapper(LinearLayout wrapper, TerminalSession session, int index, TerminalSession current) {
        // Keep width in sync when session count changes (3/4/5+).
        int pipW = getSessionPipWidthPx(mTermuxService != null ? mTermuxService.getTermuxSessionsSize() : 1);
        LinearLayout.LayoutParams wlp = (LinearLayout.LayoutParams) wrapper.getLayoutParams();
        if (wlp == null || wlp.width != pipW) {
            if (wlp == null) wlp = new LinearLayout.LayoutParams(pipW, LinearLayout.LayoutParams.WRAP_CONTENT);
            wlp.width = pipW;
            wlp.height = LinearLayout.LayoutParams.WRAP_CONTENT;
            wlp.setMarginEnd(dp(8));
            wrapper.setLayoutParams(wlp);
        }

        LinearLayout labelRow = (LinearLayout) wrapper.getChildAt(0);
        com.google.android.material.textview.MaterialTextView badge =
            (com.google.android.material.textview.MaterialTextView) labelRow.getChildAt(0);
        String badgeText = String.valueOf(index + 1);
        if (!badgeText.contentEquals(badge.getText())) badge.setText(badgeText);

        View nameView = labelRow.findViewWithTag("name");
        if (nameView instanceof com.google.android.material.textview.MaterialTextView) {
            com.google.android.material.textview.MaterialTextView nameLabel =
                (com.google.android.material.textview.MaterialTextView) nameView;
            String name = (session.mSessionName == null) ? "" : session.mSessionName.trim();
            String title = session.getTitle();
            title = (title == null) ? "" : title.trim();
            if ("~".equals(title)) title = ""; // plain home marker is noisy in compact strip
            String display;
            if (!name.isEmpty() && !title.isEmpty() && !name.equals(title) && !"~".equals(name)) {
                display = name + " • " + shortenSessionLabel(title);
            } else if (!name.isEmpty() && !"~".equals(name)) {
                display = name;
            } else if (!title.isEmpty()) {
                display = shortenSessionLabel(title);
            } else {
                display = "";
            }
            if (!display.equals(nameLabel.getText().toString())) nameLabel.setText(display);
            nameLabel.setVisibility(display.isEmpty() ? View.GONE : View.VISIBLE);
        }

        for (int i = 1; i < wrapper.getChildCount(); i++) {
            View child = wrapper.getChildAt(i);
            if (child instanceof com.termux.app.terminal.MiniTerminalPipView) {
                LinearLayout.LayoutParams pipLp = (LinearLayout.LayoutParams) child.getLayoutParams();
                int pipH = dp(56);
                if (pipLp == null || pipLp.width != pipW || pipLp.height != pipH) {
                    child.setLayoutParams(new LinearLayout.LayoutParams(pipW, pipH));
                }
                com.termux.app.terminal.MiniTerminalPipView pip = (com.termux.app.terminal.MiniTerminalPipView) child;
                pip.setSession(session);
                pip.setActive(session == current);
            }
        }
    }

    private static String shortenSessionLabel(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.isEmpty() || "~".equals(v)) return "";
        // Show basename-like tail for long paths/titles to keep pips readable.
        if (v.length() > 18 && v.contains("/")) {
            int slash = v.lastIndexOf('/');
            if (slash >= 0 && slash < v.length() - 1) v = v.substring(slash + 1);
        }
        return v;
    }

    public void notifyPipUpdate(TerminalSession session) {
        LinearLayout strip = findViewById(R.id.session_strip);
        if (strip == null) return;
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            if (!(child instanceof LinearLayout)) continue;
            LinearLayout wrapper = (LinearLayout) child;
            for (int j = 0; j < wrapper.getChildCount(); j++) {
                View inner = wrapper.getChildAt(j);
                if (inner instanceof com.termux.app.terminal.MiniTerminalPipView) {
                    com.termux.app.terminal.MiniTerminalPipView pip = (com.termux.app.terminal.MiniTerminalPipView) inner;
                    if (pip.getSession() == session) { pip.notifyUpdate(); return; }
                }
            }
        }
    }

    private void showPackageManagerDialog() {
        android.view.View view = getLayoutInflater().inflate(R.layout.m3_package_manager_dialog, null, false);
        com.google.android.material.tabs.TabLayout tabs = view.findViewById(R.id.m3_pkg_tabs);
        android.widget.EditText search = view.findViewById(R.id.m3_pkg_search);
        android.widget.ProgressBar progress = view.findViewById(R.id.m3_pkg_progress);
        android.widget.TextView status = view.findViewById(R.id.m3_pkg_status);
        RecyclerView list = view.findViewById(R.id.m3_pkg_list);
        android.widget.TextView empty = view.findViewById(R.id.m3_pkg_empty);

        tabs.addTab(tabs.newTab().setText(R.string.m3_packages_tab_installed));
        tabs.addTab(tabs.newTab().setText(R.string.m3_packages_tab_available));

        final java.util.ArrayList<String[]> installed = new java.util.ArrayList<>(); // [name,version,desc]
        final java.util.ArrayList<String[]> available = new java.util.ArrayList<>();
        final java.util.HashSet<String> installedNames = new java.util.HashSet<>();
        final boolean[] loaded = {false, false};
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

        PackageAdapter adapter = new PackageAdapter(this, (entry, installedTab, isInstalled) ->
            showPackageDetailDialog(entry, installedTab, isInstalled));
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setItemAnimator(null);
        list.setAdapter(adapter);

        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setView(view).create();
        try { com.termux.shared.view.M3DialogUtils.applyM3Window(dialog, true); } catch (Throwable ignored) {}

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            boolean instTab = tabs.getSelectedTabPosition() == 0;
            java.util.ArrayList<String[]> src = instTab ? installed : available;
            boolean ready = instTab ? loaded[0] : loaded[1];
            String q = search.getText() == null ? "" : search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            if (!ready) {
                progress.setVisibility(View.VISIBLE);
                list.setVisibility(View.GONE);
                empty.setVisibility(View.GONE);
                status.setText(R.string.m3_packages_loading);
                return;
            }
            progress.setVisibility(View.GONE);
            java.util.ArrayList<String[]> filtered = new java.util.ArrayList<>();
            for (String[] e : src)
                if (q.isEmpty() || e[0].toLowerCase(java.util.Locale.ROOT).contains(q)) filtered.add(e);
            status.setText(getString(R.string.m3_packages_count, filtered.size(), src.size()));
            boolean noResults = filtered.isEmpty();
            empty.setVisibility(noResults ? View.VISIBLE : View.GONE);
            list.setVisibility(noResults ? View.GONE : View.VISIBLE);
            if (noResults) empty.setText(q.isEmpty() ? R.string.m3_packages_none : R.string.m3_packages_no_match);
            adapter.submit(filtered, instTab, installedNames);
        };

        tabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener() {
            public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab) { render[0].run(); }
            public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab) {}
            public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab) {}
        });
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                handler.removeCallbacks(render[0]);
                handler.postDelayed(render[0], 120L);
            }
        });
        dialog.setOnDismissListener(d -> handler.removeCallbacks(render[0]));
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            int margin = (int) (12 * getResources().getDisplayMetrics().density);
            window.setLayout(getResources().getDisplayMetrics().widthPixels - margin * 2,
                WindowManager.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        }
        render[0].run();

        new Thread(() -> {
            java.util.ArrayList<String[]> inst = loadInstalledPackages();
            java.util.ArrayList<String[]> avail = loadAvailablePackages();
            avail.addAll(loadProjects());
            java.util.Collections.sort(avail, (a, b) -> a[0].compareToIgnoreCase(b[0]));
            synchronized (installed) { installed.clear(); installed.addAll(inst); installedNames.clear(); for (String[] e : inst) installedNames.add(e[0]); loaded[0]=true; }
            synchronized (available) { available.clear(); available.addAll(avail); loaded[1]=true; }
            runOnUiThread(render[0]);
        }).start();
    }

    private void showPackageDetailDialog(String[] entry, boolean installedTab, boolean alreadyInstalled) {
        if (isProjectEntry(entry)) {
            String cmd = entry.length > 3 && entry[3] != null ? entry[3] : "";
            String msg = "";
            if (entry.length > 2 && entry[2] != null && !entry[2].isEmpty()) msg += entry[2] + "\n\n";
            msg += getString(R.string.m3_packages_project_warning) + "\n\n";
            if (entry.length > 5 && entry[5] != null && !entry[5].isEmpty())
                msg += getString(R.string.m3_packages_project_repo, entry[5]) + "\n\n";
            if (!cmd.isEmpty()) msg += getString(R.string.m3_packages_project_cmd, cmd);
            com.termux.shared.interact.MessageDialogUtils.showMessage(this, entry[0], msg,
                getString(R.string.m3_packages_project_install), (d, w) -> runPackageCommand(cmd, entry[0]),
                getString(android.R.string.cancel), null, null);
            return;
        }
        String msg = "";
        if (entry[1] != null && !entry[1].isEmpty()) msg += getString(R.string.m3_packages_version, entry[1]) + "\n\n";
        if (entry[2] != null && !entry[2].isEmpty()) msg += entry[2] + "\n\n";
        msg += getString(R.string.m3_packages_repo_info);
        msg += "\n\n" + getString(installedTab ? R.string.m3_packages_cmd_uninstall : R.string.m3_packages_cmd_install, entry[0]);
        String positive = getString(installedTab ? R.string.m3_packages_uninstall
            : (alreadyInstalled ? R.string.m3_packages_reinstall : R.string.m3_packages_install));
        String command = installedTab ? "pkg uninstall -y " + entry[0] + "\n" : "pkg install -y " + entry[0] + "\n";
        com.termux.shared.interact.MessageDialogUtils.showMessage(this, entry[0], msg,
            positive, (d, w) -> runPackageCommand(command, entry[0]),
            getString(android.R.string.cancel), null, null);
    }

    private interface PackageClickListener {
        void onPackageClick(String[] entry, boolean installedTab, boolean installed);
    }

    private static class PackageAdapter extends RecyclerView.Adapter<PackageAdapter.PackageViewHolder> {
        private final java.util.List<String[]> mItems = new java.util.ArrayList<>();
        private final android.view.LayoutInflater mInflater;
        private final android.content.Context mContext;
        private final PackageClickListener mListener;
        private boolean mInstalledTab;
        private java.util.Set<String> mInstalledNames = java.util.Collections.emptySet();

        PackageAdapter(android.content.Context context, PackageClickListener listener) {
            mContext = context;
            mInflater = android.view.LayoutInflater.from(context);
            mListener = listener;
        }

        void submit(java.util.List<String[]> items, boolean installedTab, java.util.Set<String> installedNames) {
            mItems.clear();
            mItems.addAll(items);
            mInstalledTab = installedTab;
            mInstalledNames = installedNames;
            notifyDataSetChanged();
        }

        @Override
        public PackageViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View itemView = mInflater.inflate(R.layout.m3_package_row, parent, false);
            return new PackageViewHolder(itemView);
        }

        @Override
        public void onBindViewHolder(PackageViewHolder holder, int position) {
            final String[] entry = mItems.get(position);
            holder.name.setText(entry[0]);
            boolean installed = mInstalledNames.contains(entry[0]);
            if (TermuxActivity.isProjectEntry(entry)) {
                holder.sub.setText(entry.length > 2 && entry[2] != null ? entry[2] : "");
            } else if (mInstalledTab) {
                holder.sub.setText(entry[1] != null && !entry[1].isEmpty()
                    ? mContext.getString(R.string.m3_packages_version_short, entry[1]) : mContext.getString(R.string.m3_packages_installed));
            } else {
                holder.sub.setText(installed
                    ? mContext.getString(R.string.m3_packages_installed_repo)
                    : mContext.getString(R.string.m3_packages_repo));
            }
            holder.itemView.setOnClickListener(v -> mListener.onPackageClick(entry, mInstalledTab, installed));
        }

        @Override
        public int getItemCount() {
            return mItems.size();
        }

        static class PackageViewHolder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView sub;

            PackageViewHolder(View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.pkg_name);
                sub = itemView.findViewById(R.id.pkg_sub);
            }
        }
    }

    public boolean isInstallSession(TerminalSession session) {
        return session != null && session.mSessionName != null && session.mSessionName.startsWith(M3_INSTALL_SESSION_PREFIX);
    }

    private void runPackageCommand(String cmd, String label) {
        if (mTermuxTerminalSessionActivityClient == null) return;
        TerminalSession session = mTermuxTerminalSessionActivityClient.addNewSession(false,
            M3_INSTALL_SESSION_PREFIX + label);
        if (session == null) return;
        String body = cmd.trim();
        session.write("(\n" + body + "\n)\nrc=$?\nexit $rc\n");
    }

    private java.util.ArrayList<String[]> loadInstalledPackages() {
        java.util.ArrayList<String[]> list = new java.util.ArrayList<>();
        java.io.File f = new java.io.File(com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/var/lib/dpkg/status");
        if (!f.exists()) return list;
        String pkg=null, ver=null, desc=null, status=null;
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(f))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("Package: ")) pkg = line.substring(9).trim();
                else if (line.startsWith("Version: ")) ver = line.substring(9).trim();
                else if (line.startsWith("Status: ")) status = line.substring(8).trim();
                else if (line.startsWith("Description: ")) desc = line.substring(13).trim();
                else if (line.isEmpty()) {
                    if (pkg != null && "install ok installed".equals(status)) list.add(new String[]{pkg, ver, desc});
                    pkg=ver=desc=status=null;
                }
            }
            if (pkg != null && "install ok installed".equals(status)) list.add(new String[]{pkg, ver, desc});
        } catch (Exception ignored) {}
        java.util.Collections.sort(list, (a,b)-> a[0].compareToIgnoreCase(b[0]));
        return list;
    }

    private static boolean isProjectEntry(String[] entry) {
        return entry != null && entry.length > 3 && entry[3] != null && !entry[3].isEmpty();
    }

    private java.util.ArrayList<String[]> loadProjects() {
        java.util.ArrayList<String[]> list = new java.util.ArrayList<>();
        list.add(new String[]{"core-termux", "4.27.2", "Entorno de desarrollo modular para Termux (CLI core)", "curl -fsSL https://raw.githubusercontent.com/DevCoreXOfficial/core-termux/main/install.sh | bash\n", "", "https://github.com/DevCoreXOfficial/core-termux"});
        list.add(new String[]{"nvchad-termux", "GitHub", "Configuración NvChad/Neovim para Termux", "pkg install -y git\ngit clone https://github.com/DevCoreXOfficial/nvchad-termux.git\ncd nvchad-termux\nbash nvchad.sh\n", "", "https://github.com/DevCoreXOfficial/nvchad-termux"});
        list.add(new String[]{"termux-n8n", "GitHub", "Instalador nativo de n8n para Termux ARM64", "pkg install -y curl\ncurl -o termux-n8n.sh https://raw.githubusercontent.com/DevCoreXOfficial/termux-n8n/main/termux-n8n.sh\nbash termux-n8n.sh\n", "", "https://github.com/DevCoreXOfficial/termux-n8n"});
        list.add(new String[]{"fix-termux-limits", "GitHub", "Optimiza límites y background de Termux vía ADB Wi-Fi", "pkg install -y git android-tools\ngit clone https://github.com/DevCoreXOfficial/fix-termux-limits.git\ncd fix-termux-limits\nbash fix-termux-limits.sh\n", "", "https://github.com/DevCoreXOfficial/fix-termux-limits"});
        list.add(new String[]{"termux-ui", "GitHub", "TUI de ajustes para Termux y front-end de core-termux", "curl -fsSL https://raw.githubusercontent.com/Theblackcat98/termux-ui/main/install.sh | bash\n", "", "https://github.com/Theblackcat98/termux-ui"});
        list.add(new String[]{"android-sdk-termux", "GitHub", "SDK y NDK de Android instalados en Termux", "curl -sL https://github.com/Keyaru-code/android-sdk-termux/raw/main/android-sdk.sh | bash\n", "", "https://github.com/Keyaru-code/android-sdk-termux"});
        list.add(new String[]{"termux-all-packages-installer", "GitHub", "Colección de herramientas dev, web, media y proot", "pkg install -y git\ngit clone https://github.com/Mraprguild/termux-all-packages-installer.git\ncd termux-all-packages-installer\nbash install.sh\n", "", "https://github.com/Mraprguild/termux-all-packages-installer"});
        list.add(new String[]{"termux-dev-setup", "GitHub", "Setup de desarrollo: Python, Node, Rust, Go y más", "curl -fsSL https://raw.githubusercontent.com/jothi-prasath/termux-dev-setup/master/setup.sh | bash\n", "", "https://github.com/jothi-prasath/termux-dev-setup"});
        list.add(new String[]{"ternux", "GitHub", "Escritorio Linux ARM64 rootless vía PRoot y Termux:X11", "pkg update -y && pkg upgrade -y && pkg install -y curl wget && bash -c 's=$(mktemp) && (curl -fsSL https://raw.githubusercontent.com/soobujmiah/ternux/f578a0049b9f542a6cf2dd6a002583fea4124ecf/install.sh -o \"$s\" || wget -qO \"$s\" https://raw.githubusercontent.com/soobujmiah/ternux/f578a0049b9f542a6cf2dd6a002583fea4124ecf/install.sh) && bash \"$s\"; r=$?; rm -f \"$s\"; exit \"$r\"'\n", "", "https://github.com/soobujmiah/ternux"});
        java.util.Collections.sort(list, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        return list;
    }

    private java.util.ArrayList<String[]> loadAvailablePackages() {
        java.util.ArrayList<String[]> list = new java.util.ArrayList<>();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(getAssets().open("packages.txt")))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.contains("...") || line.contains(" ")) continue;
                list.add(new String[]{line, null, null});
            }
        } catch (Exception ignored) {}
        java.util.Collections.sort(list, (a,b)-> a[0].compareToIgnoreCase(b[0]));
        return list;
    }




    @SuppressLint("RtlHardcoded")
    @Override
    public void onBackPressed() {
        if (getDrawer().isDrawerOpen(Gravity.START)) {
            getDrawer().closeDrawers();
        } else {
            finishActivityIfNotFinishing();
        }
    }

    public void finishActivityIfNotFinishing() {
        // prevent duplicate calls to finish() if called from multiple places
        if (!TermuxActivity.this.isFinishing()) {
            finish();
        }
    }

    /** Show M3 styled toast and dismiss the last one if still visible. */
    public void showToast(String text, boolean longDuration) {
        if (text == null || text.isEmpty()) return;
        if (mLastToast != null) mLastToast.cancel();
        android.view.View v = getLayoutInflater().inflate(R.layout.m3_toast, null);
        String message = text;
        java.util.regex.Matcher sessionPrefix = java.util.regex.Pattern.compile("^\\[(\\d+)\\]\\s*").matcher(text);
        if (sessionPrefix.find()) {
            com.google.android.material.textview.MaterialTextView badge = v.findViewById(R.id.m3_toast_badge);
            badge.setText(sessionPrefix.group(1));
            badge.setVisibility(View.VISIBLE);
            message = text.substring(sessionPrefix.end());
        }
        ((com.google.android.material.textview.MaterialTextView) v.findViewById(R.id.m3_toast_text)).setText(message);
        mLastToast = new Toast(getApplicationContext());
        mLastToast.setDuration(longDuration ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT);
        mLastToast.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, dp(96));
        mLastToast.setView(v);
        mLastToast.show();
    }




    private androidx.appcompat.app.AlertDialog mContextMenuDialog;

    private void addContextMenuItem(LinearLayout container, int iconRes, String text, boolean enabled, boolean checkable, boolean checked, Runnable action) {
        View item = getLayoutInflater().inflate(R.layout.m3_context_menu_item, container, false);
        ((android.widget.ImageView) item.findViewById(R.id.menu_item_icon)).setImageResource(iconRes);
        ((TextView) item.findViewById(R.id.menu_item_text)).setText(text);
        com.google.android.material.switchmaterial.SwitchMaterial sw = item.findViewById(R.id.menu_item_switch);
        if (checkable) { sw.setVisibility(View.VISIBLE); sw.setChecked(checked); sw.setClickable(false); }
        item.setEnabled(enabled); item.setAlpha(enabled ? 1f : 0.5f);
        item.setOnClickListener(v -> { if (mContextMenuDialog != null) mContextMenuDialog.dismiss(); action.run(); });
        container.addView(item);
    }

    public void showM3MessageDialog(String title, String message, int iconRes) {
        View content = getLayoutInflater().inflate(R.layout.m3_context_menu, null, false);
        LinearLayout items = content.findViewById(R.id.m3_context_menu_items);
        View header = getLayoutInflater().inflate(R.layout.m3_context_menu_item, items, false);
        ((android.widget.ImageView) header.findViewById(R.id.menu_item_icon)).setImageResource(iconRes);
        ((TextView) header.findViewById(R.id.menu_item_text)).setText(title);
        header.setClickable(false); header.setFocusable(false);
        items.addView(header);
        com.google.android.material.textview.MaterialTextView body = new com.google.android.material.textview.MaterialTextView(this);
        body.setText(message);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        body.setPadding(pad, pad/2, pad, pad);
        body.setTextColor(com.termux.shared.theme.ThemeUtils.getSystemAttrColor(this, R.attr.colorOnSurface, 0xFF222222));
        items.addView(body);
        androidx.appcompat.app.AlertDialog d = new MaterialAlertDialogBuilder(this).setView(content).create();
        try { com.termux.shared.view.M3DialogUtils.applyM3Window(d, true); } catch (Throwable ignored) {}
        d.show();
    }

    public void showSessionContextMenu(TerminalSession session) {
        if (session == null) return;
        // Open rename dialog directly as requested
        mTermuxTerminalSessionActivityClient.renameSession(session);
    }

    public void showTermuxContextMenu() {
        TerminalSession currentSession = getCurrentSession();
        if (currentSession == null) return;
        View content = getLayoutInflater().inflate(R.layout.m3_context_menu, null, false);
        LinearLayout items = content.findViewById(R.id.m3_context_menu_items);
        boolean autoFillEnabled = mTerminalView.isAutoFillEnabled();
        addContextMenuItem(items, R.drawable.ic_m3_link, getString(R.string.action_select_url), true, false, false, () -> mTermuxTerminalViewClient.showUrlSelection());
        addContextMenuItem(items, R.drawable.ic_m3_share, getString(R.string.action_share_transcript), true, false, false, () -> mTermuxTerminalViewClient.shareSessionTranscript());
        if (!DataUtils.isNullOrEmpty(mTerminalView.getStoredSelectedText()))
            addContextMenuItem(items, R.drawable.ic_m3_share, getString(R.string.action_share_selected_text), true, false, false, () -> mTermuxTerminalViewClient.shareSelectedText());
        if (autoFillEnabled) addContextMenuItem(items, R.drawable.ic_m3_person, getString(R.string.action_autofill_username), true, false, false, () -> mTerminalView.requestAutoFillUsername());
        if (autoFillEnabled) addContextMenuItem(items, R.drawable.ic_m3_person, getString(R.string.action_autofill_password), true, false, false, () -> mTerminalView.requestAutoFillPassword());
        addContextMenuItem(items, R.drawable.ic_m3_restart, getString(R.string.action_reset_terminal), true, false, false, () -> onResetTerminalSession(currentSession));
        addContextMenuItem(items, R.drawable.ic_m3_power, getResources().getString(R.string.action_kill_process, currentSession.getPid()), currentSession.isRunning(), false, false, () -> showKillSessionDialog(currentSession));
        addContextMenuItem(items, R.drawable.ic_m3_lightbulb, getString(R.string.action_toggle_keep_screen_on), true, true, mPreferences.shouldKeepScreenOn(), this::toggleKeepScreenOn);
        addContextMenuItem(items, R.drawable.ic_m3_help, getString(R.string.action_open_help), true, false, false, () -> ActivityUtils.startActivity(this, new Intent(this, HelpActivity.class)));
        addContextMenuItem(items, R.drawable.ic_m3_settings, getString(R.string.action_open_settings), true, false, false, () -> ActivityUtils.startActivity(this, new Intent(this, SettingsActivity.class)));
        addContextMenuItem(items, R.drawable.ic_m3_report, getString(R.string.action_report_issue), true, false, false, () -> mTermuxTerminalViewClient.reportIssueFromTranscript());
        mContextMenuDialog = new MaterialAlertDialogBuilder(this).setView(content).create();
        try { com.termux.shared.view.M3DialogUtils.applyM3Window(mContextMenuDialog, false); } catch (Throwable ignored) {}
        mContextMenuDialog.show();
        if (mContextMenuDialog.getWindow() != null) {
            int margin = (int) (8 * getResources().getDisplayMetrics().density);
            int width = getResources().getDisplayMetrics().widthPixels - margin * 2;
            mContextMenuDialog.getWindow().setLayout(width, android.view.WindowManager.LayoutParams.WRAP_CONTENT);
            mContextMenuDialog.getWindow().setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        }
    }


    private void applyM3ThemeIfChanged(boolean forceRecreate) {
        android.content.SharedPreferences p = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        String accent = p.getString(M3ThemeHelper.PREF_ACCENT, "default");
        String mode = p.getString(M3ThemeHelper.PREF_MODE, "system");
        String lang = p.getString(M3ThemeHelper.PREF_LANGUAGE, "system");
        boolean first = mAppliedM3Accent == null || mAppliedM3Mode == null || mAppliedM3Language == null;
        boolean accentChanged = !accent.equals(mAppliedM3Accent);
        boolean modeChanged = !mode.equals(mAppliedM3Mode);
        boolean languageChanged = !lang.equals(mAppliedM3Language);
        boolean changed = accentChanged || modeChanged || languageChanged;
        boolean systemMismatch = M3ThemeHelper.isSystemMode(this) && !M3ThemeHelper.isNightMatchingSystem(this);
        if (!forceRecreate && !changed && !systemMismatch) return;
        mAppliedM3Accent = accent; mAppliedM3Mode = mode; mAppliedM3Language = lang;
        if (forceRecreate || (!first && (changed || systemMismatch))) {
            M3ThemeHelper.applyMode(this);
            M3ThemeHelper.recreateForHomeReturn(this);
            return;
        }
        applyTerminalToolbarStyling();
        refreshSessionStrip();
    }

    private void recreateForHiddenAppearanceChange() {
        if (mIsInvalidState || isFinishing() || isDestroyed()) return;
        android.content.SharedPreferences p = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        String accent = p.getString(M3ThemeHelper.PREF_ACCENT, "default");
        String mode = p.getString(M3ThemeHelper.PREF_MODE, "system");
        String lang = p.getString(M3ThemeHelper.PREF_LANGUAGE, "system");
        if (accent.equals(mAppliedM3Accent) && mode.equals(mAppliedM3Mode) && lang.equals(mAppliedM3Language)) return;
        mAppliedM3Accent = accent; mAppliedM3Mode = mode; mAppliedM3Language = lang;
        M3ThemeHelper.recreateInstantly(this);
    }

    @Override
    public void onM3ThemeChanged() { applyM3ThemeIfChanged(false); }

    public void reloadTerminalStyling() {
        if (mTermuxTerminalSessionActivityClient != null) mTermuxTerminalSessionActivityClient.checkForFontAndColors();
        if (mTermuxTerminalViewClient != null) mTermuxTerminalViewClient.onReloadActivityStyling();
        com.termux.app.theme.TerminalWallpaperHelper.applyToActivity(this);
        if (mTerminalView != null) mTerminalView.invalidate();
    }
    /** Hook system menu to show context menu instead. */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        showTermuxContextMenu();
        return false;
    }


    private void showKillSessionDialog(TerminalSession session) {
        if (session == null) return;

        View cv = getLayoutInflater().inflate(com.termux.shared.R.layout.dialog_show_message, null, false);
        ((android.widget.TextView)cv.findViewById(com.termux.shared.R.id.dialog_title)).setText(getString(R.string.action_kill_process, session.getPid()));
        ((android.widget.TextView)cv.findViewById(com.termux.shared.R.id.dialog_message)).setText(R.string.title_confirm_kill_process);
        androidx.appcompat.app.AlertDialog d = new MaterialAlertDialogBuilder(this).setView(cv)
            .setPositiveButton(R.string.action_kill_process_confirm, (dialog,id)->{dialog.dismiss(); if (mTermuxTerminalSessionActivityClient != null) mTermuxTerminalSessionActivityClient.closeSession(session); else session.finishIfRunning();})
            .setNegativeButton(android.R.string.cancel, null).create();
        try { com.termux.shared.view.M3DialogUtils.applyM3Window(d, true); } catch (Throwable ignored) {}
        d.show();
    }

    public void clearTerminalScreen(TerminalSession session) {
        if (session == null) return;
        TerminalEmulator emulator = session.getEmulator();
        if (emulator != null && emulator.isAlternateBufferActive()) return;
        clearTerminalViewState();
        session.clearScreen();
    }

    private void clearTerminalViewState() {
        if (mTerminalView != null) {
            mTerminalView.stopTextSelectionMode(true);
            mTerminalView.unsetStoredSelectedText();
            mTerminalView.resetScrollState();
        }
        if (mLastToast != null) mLastToast.cancel();
    }

    private void onResetTerminalSession(TerminalSession session) {
        if (session != null) {
            clearTerminalViewState();
            session.reset();
            session.clearScreen();

            if (mTermuxTerminalSessionActivityClient != null)
                mTermuxTerminalSessionActivityClient.onResetTerminalSession();
        }
    }
    private void toggleKeepScreenOn() {
        if (mTerminalView.getKeepScreenOn()) {
            mTerminalView.setKeepScreenOn(false);
            mPreferences.setKeepScreenOn(false);
        } else {
            mTerminalView.setKeepScreenOn(true);
            mPreferences.setKeepScreenOn(true);
        }
    }



    private void requestFirstRunPermissionsIfNeeded() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (!prefs.getBoolean(PREF_FIRST_RUN_ALL_FILES_REQUESTED, false)) {
            prefs.edit().putBoolean(PREF_FIRST_RUN_ALL_FILES_REQUESTED, true).apply();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                PermissionUtils.requestManageStorageExternalPermission(this, REQUEST_FIRST_RUN_ALL_FILES);
                return;
            }
            prefs.edit().putBoolean(PREF_FIRST_RUN_ALL_FILES_FINISHED, true).apply();
        }
        if (!prefs.getBoolean(PREF_FIRST_RUN_ALL_FILES_FINISHED, false))
            return;
        if (!prefs.getBoolean(PREF_FIRST_RUN_BATTERY_REQUESTED, false)) {
            prefs.edit().putBoolean(PREF_FIRST_RUN_BATTERY_REQUESTED, true).apply();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                !PermissionUtils.checkIfBatteryOptimizationsDisabled(this))
                PermissionUtils.requestDisableBatteryOptimizations(this, REQUEST_FIRST_RUN_BATTERY);
        }
    }

    /**
     * For processes to access primary external storage (/sdcard, /storage/emulated/0, ~/storage/shared),
     * termux needs to be granted legacy WRITE_EXTERNAL_STORAGE or MANAGE_EXTERNAL_STORAGE permissions
     * if targeting targetSdkVersion 30 (android 11) and running on sdk 30 (android 11) and higher.
     */
    public void requestStoragePermission(boolean isPermissionCallback) {
        new Thread() {
            @Override
            public void run() {
                // Do not ask for permission again
                int requestCode = isPermissionCallback ? -1 : PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION;

                // If permission is granted, then also setup storage symlinks.
                if(PermissionUtils.checkAndRequestLegacyOrManageExternalStoragePermission(
                    TermuxActivity.this, requestCode, true, !isPermissionCallback)) {
                    if (isPermissionCallback)
                        Logger.logInfoAndShowToast(TermuxActivity.this, LOG_TAG,
                            getString(com.termux.shared.R.string.msg_storage_permission_granted_on_request));

                    TermuxInstaller.setupStorageSymlinks(TermuxActivity.this);
                } else {
                    if (isPermissionCallback)
                        Logger.logInfoAndShowToast(TermuxActivity.this, LOG_TAG,
                            getString(com.termux.shared.R.string.msg_storage_permission_not_granted_on_request));
                }
            }
        }.start();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Logger.logVerbose(LOG_TAG, "onActivityResult: requestCode: " + requestCode + ", resultCode: "  + resultCode + ", data: "  + IntentUtils.getIntentString(data));
        if (requestCode == REQUEST_FIRST_RUN_ALL_FILES) {
            PreferenceManager.getDefaultSharedPreferences(this).edit().putBoolean(PREF_FIRST_RUN_ALL_FILES_FINISHED, true).apply();
            requestFirstRunPermissionsIfNeeded();
        } else if (requestCode == REQUEST_FIRST_RUN_BATTERY) {
            requestFirstRunPermissionsIfNeeded();
        } else if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        Logger.logVerbose(LOG_TAG, "onRequestPermissionsResult: requestCode: " + requestCode + ", permissions: "  + Arrays.toString(permissions) + ", grantResults: "  + Arrays.toString(grantResults));
        if (requestCode == PermissionUtils.REQUEST_GRANT_STORAGE_PERMISSION) {
            requestStoragePermission(true);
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

    public ExtraKeysView getExtraKeysView() {
        return mExtraKeysView;
    }

    public TermuxTerminalExtraKeys getTermuxTerminalExtraKeys() {
        return mTermuxTerminalExtraKeys;
    }

    public void setExtraKeysView(ExtraKeysView extraKeysView) {
        mExtraKeysView = extraKeysView;
    }

    public DrawerLayout getDrawer() {
        return (DrawerLayout) findViewById(R.id.drawer_layout);
    }


    public ViewPager getTerminalToolbarViewPager() {
        return (ViewPager) findViewById(R.id.terminal_toolbar_view_pager);
    }

    public float getTerminalToolbarDefaultHeight() {
        return mTerminalToolbarDefaultHeight;
    }

    public boolean isTerminalViewSelected() {
        ViewPager p = getTerminalToolbarViewPager();
        return p == null || p.getCurrentItem() == 0;
    }

    public boolean isTerminalToolbarTextInputViewSelected() {
        ViewPager p = getTerminalToolbarViewPager();
        return p != null && p.getCurrentItem() == 1;
    }


    public void termuxSessionListNotifyUpdated() {
        if (mTermuxSessionListViewController != null) mTermuxSessionListViewController.notifyDataSetChanged();
        refreshSessionStrip();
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
        if (mTermuxActivityBroadcastReceiverRegistered) return;
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_NOTIFY_APP_CRASH);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_RELOAD_STYLE);
        intentFilter.addAction(TERMUX_ACTIVITY.ACTION_REQUEST_PERMISSIONS);

        try {
            registerReceiver(mTermuxActivityBroadcastReceiver, intentFilter);
            mTermuxActivityBroadcastReceiverRegistered = true;
        } catch (Throwable ignored) {}
    }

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

            if (!mIsVisible) {
                if (TERMUX_ACTIVITY.ACTION_RELOAD_STYLE.equals(intent.getAction()) &&
                        intent.getBooleanExtra(TERMUX_ACTIVITY.EXTRA_RECREATE_ACTIVITY, true))
                    recreateForHiddenAppearanceChange();
                return;
            }

            fixTermuxActivityBroadcastReceiverIntent(intent);

            switch (intent.getAction()) {
                case Intent.ACTION_CONFIGURATION_CHANGED:
                    if (M3ThemeHelper.syncSystemNightMode(context)) applyM3ThemeIfChanged(true);
                    return;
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
                default:
            }
        }
    }

    private void reloadActivityStyling(boolean recreateActivity) {
        if (mProperties != null) {
            reloadProperties();

            if (mExtraKeysView != null) {
                mExtraKeysView.setButtonTextAllCaps(mProperties.shouldExtraKeysTextBeAllCaps());
                mExtraKeysView.reload(mTermuxTerminalExtraKeys.getExtraKeysInfo(), mTerminalToolbarDefaultHeight);
            }

            // M3ThemeHelper controls night mode.
        }

        setMargins();
        setTerminalToolbarHeight();
        applyTerminalToolbarStyling();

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
            M3ThemeHelper.recreateInstantly(this);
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
