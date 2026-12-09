package com.muteads.local;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.muteads.local.data.AppCatalog;
import com.muteads.local.ui.ActivityTabView;
import com.muteads.local.ui.AppsTabView;
import com.muteads.local.ui.FloatingNavBar;
import com.muteads.local.ui.OnboardingView;
import com.muteads.local.ui.RulesTabView;
import com.muteads.local.ui.ShieldTabView;
import com.muteads.local.ui.SkyBackdropView;
import com.muteads.local.ui.UiTokens;

/** Main shell hosting the 3-step Onboarding Wizard or 4-tab UI with floating pill bottom bar. */
public class MainActivity extends Activity {
    private static final int REQ_VPN = 42;
    public static final String EXTRA_TAB = "tab_index";

    private FrameLayout rootLayout;
    private SkyBackdropView skyBackdrop;
    private FrameLayout tabHost;
    private FloatingNavBar navBar;

    private ShieldTabView shieldTab;
    private AppsTabView appsTab;
    private ActivityTabView activityTab;
    private RulesTabView rulesTab;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refreshVisibleTab();
            handler.postDelayed(this, 1200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleIntent(getIntent());
        renderRoot();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
        renderRoot();
    }

    private boolean isTrustedIntentCaller() {
        if (Build.VERSION.SDK_INT >= 34) {
            int uid = getLaunchedFromUid();
            return uid == Process.myUid() || uid == Process.SHELL_UID || uid == Process.ROOT_UID;
        }
        String caller = getCallingPackage();
        return caller == null || getPackageName().equals(caller);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            intent.removeExtra("target");
            intent.removeExtra("blocklist");
            intent.removeExtra("autostart");
            return;
        }
        boolean trusted = isTrustedIntentCaller();
        String target = intent.getStringExtra("target");
        if (target != null && !target.trim().isEmpty()) {
            intent.removeExtra("target");
            if (trusted) BlockRules.setTargetPackage(this, target.trim());
        }
        String blocklist = intent.getStringExtra("blocklist");
        if (blocklist != null && !blocklist.trim().isEmpty()) {
            intent.removeExtra("blocklist");
            if (trusted) BlockRules.setPatternsText(this, blocklist);
        }
        if (intent.getBooleanExtra("autostart", false)) {
            intent.removeExtra("autostart");
            if (trusted) {
                BlockRules.setOnboardingDone(this, true);
                startVpnFlow();
            }
        }
    }

    private void renderRoot() {
        if (!BlockRules.isOnboardingDone(this)) {
            OnboardingView wizard = new OnboardingView(this, new OnboardingView.Callback() {
                @Override
                public void onRequestVpnPermissionAndFinish() {
                    BlockRules.setOnboardingDone(MainActivity.this, true);
                    renderMainShell();
                    startVpnFlow();
                }

                @Override
                public void onSkipOnboarding() {
                    BlockRules.setOnboardingDone(MainActivity.this, true);
                    renderMainShell();
                }
            });
            FrameLayout shell = new FrameLayout(this);
            SkyBackdropView bg = new SkyBackdropView(this);
            bg.setActiveGlow(true);
            shell.addView(bg, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ));
            shell.addView(wizard, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ));
            setContentView(shell);
            return;
        }
        renderMainShell();
    }

    private void renderMainShell() {
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(UiTokens.BG_PRIMARY);

        skyBackdrop = new SkyBackdropView(this);
        skyBackdrop.setActiveGlow(MuteAdsVpnService.isRunning.get());
        rootLayout.addView(skyBackdrop, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        tabHost = new FrameLayout(this);
        rootLayout.addView(tabHost, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        shieldTab = new ShieldTabView(this, new ShieldTabView.HostActions() {
            @Override
            public void onToggleMasterVpn() {
                if (MuteAdsVpnService.isRunning.get() || MuteAdsVpnService.isPausedForSensitive.get()) {
                    stopVpnFlow();
                } else {
                    if (!BlockRules.isAllAppsMode(MainActivity.this)
                        && BlockRules.getProtectedApps(MainActivity.this).isEmpty()) {
                        for (String m : BlockRules.getManagedApps(MainActivity.this)) {
                            BlockRules.setAppProtected(MainActivity.this, m, true);
                        }
                    }
                    startVpnFlow();
                }
            }

            @Override
            public void onOpenAppsTab() {
                switchTab(1);
            }

            @Override
            public void onToggleSingleApp(String pkg, boolean enable) {
                toggleSingleApp(pkg, enable);
            }

            @Override
            public void onToggleAllApps(boolean enable) {
                toggleAllApps(enable);
            }
        });

        appsTab = new AppsTabView(this, this::toggleSingleApp);

        activityTab = new ActivityTabView(this);

        rulesTab = new RulesTabView(this, new RulesTabView.Actions() {
            @Override
            public void onRulesUpdated() {
                refreshAllTabs();
            }

            @Override
            public void onRerunOnboarding() {
                BlockRules.setOnboardingDone(MainActivity.this, false);
                renderRoot();
            }
        });

        navBar = new FloatingNavBar(this);
        navBar.setOnTabSelectedListener(this::switchTab);

        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        );
        navLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        int side = UiTokens.dp(this, 14);
        navLp.leftMargin = side;
        navLp.rightMargin = side;
        navLp.bottomMargin = UiTokens.dp(this, 10);
        navBar.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            } else {
                bottom = insets.getSystemWindowInsetBottom();
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            lp.bottomMargin = bottom + UiTokens.dp(this, 10);
            v.setLayoutParams(lp);
            return insets;
        });

        rootLayout.addView(navBar, navLp);
        setContentView(rootLayout);
        navBar.requestApplyInsets();

        int initialTab = getIntent() != null ? getIntent().getIntExtra(EXTRA_TAB, 0) : 0;
        switchTab(initialTab);
    }

    private void switchTab(int index) {
        if (tabHost == null || navBar == null) return;
        navBar.setSelectedTab(index);
        tabHost.removeAllViews();
        View target;
        switch (index) {
            case 1: target = appsTab; break;
            case 2: target = activityTab; break;
            case 3: target = rulesTab; break;
            default: target = shieldTab; break;
        }
        tabHost.addView(target, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        refreshVisibleTab();
    }

    private void refreshVisibleTab() {
        if (skyBackdrop != null) skyBackdrop.setActiveGlow(MuteAdsVpnService.isRunning.get());
        if (navBar == null) return;
        switch (navBar.getSelectedTab()) {
            case 0: if (shieldTab != null) shieldTab.refresh(); break;
            case 1: if (appsTab != null) appsTab.refresh(); break;
            case 2: if (activityTab != null) activityTab.refresh(); break;
            case 3: if (rulesTab != null) rulesTab.refresh(); break;
        }
    }

    private void refreshAllTabs() {
        if (skyBackdrop != null) skyBackdrop.setActiveGlow(MuteAdsVpnService.isRunning.get());
        if (shieldTab != null) shieldTab.refresh();
        if (appsTab != null) appsTab.refresh();
        if (activityTab != null) activityTab.refresh();
        if (rulesTab != null) rulesTab.refresh();
    }

    private void startVpnFlow() {
        if (!BlockRules.isAllAppsMode(this) && BlockRules.getProtectedApps(this).isEmpty()) {
            Toast.makeText(this, "Add an app first using + Add App", Toast.LENGTH_SHORT).show();
            switchTab(1);
            return;
        }
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, REQ_VPN);
        } else {
            onActivityResult(REQ_VPN, RESULT_OK, null);
        }
    }

    private void stopVpnFlow() {
        Intent i = new Intent(this, MuteAdsVpnService.class);
        i.setAction(MuteAdsVpnService.ACTION_STOP);
        startService(i);
        handler.postDelayed(this::refreshAllTabs, 220);
        refreshAllTabs();
    }

    private void toggleAllApps(boolean enable) {
        BlockRules.setAllAppsMode(this, enable);
        boolean vpnActive = MuteAdsVpnService.isRunning.get() || MuteAdsVpnService.isPausedForSensitive.get();
        if (vpnActive) {
            // syncState stops the service when no apps are left and restarts the tunnel otherwise.
            MuteAdsVpnService.syncState(this);
        } else if (enable) {
            startVpnFlow();
        }
        handler.postDelayed(this::refreshAllTabs, 240);
        refreshAllTabs();
    }

    private void toggleSingleApp(String pkg, boolean enable) {
        boolean vpnActive = MuteAdsVpnService.isRunning.get() || MuteAdsVpnService.isPausedForSensitive.get();
        if (enable) {
            if (vpnActive) {
                BlockRules.setAppProtected(this, pkg, true);
                MuteAdsVpnService.syncState(this);
                handler.postDelayed(this::refreshAllTabs, 220);
            } else {
                BlockRules.setAppProtected(this, pkg, true);
                BlockRules.setAllAppsMode(this, false);
                startVpnFlow();
            }
        } else {
            BlockRules.setAppProtected(this, pkg, false);
            MuteAdsVpnService.syncState(this);
            handler.postDelayed(this::refreshAllTabs, 220);
        }
        refreshAllTabs();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
            Intent i = new Intent(this, MuteAdsVpnService.class);
            i.setAction(MuteAdsVpnService.ACTION_START);
            startForegroundService(i);
            handler.postDelayed(this::refreshAllTabs, 300);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAllTabs();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) {
            AppCatalog.trimMemory();
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            AppCatalog.trimMemory();
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        AppCatalog.trimMemory();
        super.onDestroy();
    }
}
