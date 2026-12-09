package com.muteads.local.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.muteads.local.AddAppActivity;
import com.muteads.local.AppDetailActivity;
import com.muteads.local.BlockRules;
import com.muteads.local.MuteAdsVpnService;
import com.muteads.local.SensitiveAppWatcher;
import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.TrackerStore;

import java.util.Set;

/** Tab 1: Overview Shield status, stats, Bank/Gov safety badge, and active protected apps. */
public final class ShieldTabView extends ScrollView {
    public interface HostActions {
        void onToggleMasterVpn();
        void onOpenAppsTab();
        void onToggleSingleApp(String pkg, boolean enable);
        void onToggleAllApps(boolean enable);
    }

    private final HostActions actions;
    private final LinearLayout container;

    private TextView statusPill;
    private StatusOrbView statusOrb;
    private TextView heroTitle;
    private TextView heroSub;
    private TextView masterBtn;
    private TextView allAppsBtn;
    private TextView blockedValue;
    private TextView allowedValue;
    private TextView safetySummaryTv;
    private LinearLayout activeAppsList;

    public ShieldTabView(Context ctx, HostActions actions) {
        super(ctx);
        this.actions = actions;
        setBackgroundColor(Color.TRANSPARENT);

        container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        addView(container, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        UiTokens.applySafeScrollInsets(this, ctx, 76);

        buildUi(ctx);
        refresh();
    }

    private void buildUi(Context ctx) {
        // Header row with glowing status orb + editorial serif brand + dotted status pill
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        statusOrb = new StatusOrbView(ctx);
        LinearLayout.LayoutParams orbLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        orbLp.rightMargin = UiTokens.dp(ctx, 8);
        hdr.addView(statusOrb, orbLp);

        TextView brand = UiTokens.editorialTitle(ctx, "MuteAds", 21f, UiTokens.TEXT_PRIMARY);
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hdr.addView(brand, brandLp);

        statusPill = UiTokens.dottedBadge(ctx, "STOPPED", UiTokens.DANGER, UiTokens.DANGER_DIM, UiTokens.DANGER);
        hdr.addView(statusPill);
        container.addView(hdr, UiTokens.matchWrap(0));

        // Frosted Glass Hero Card
        LinearLayout hero = new LinearLayout(ctx);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 13);
        hero.setPadding(p, p, p, p);

        heroTitle = UiTokens.editorialTitle(ctx, "Ad Protection Stopped", 16.5f, UiTokens.TEXT_PRIMARY);
        hero.addView(heroTitle, UiTokens.matchWrap(0));

        heroSub = UiTokens.body(ctx, "Tap Start to protect your added apps.", 11.5f, UiTokens.TEXT_SECONDARY);
        hero.addView(heroSub, UiTokens.matchWrap(UiTokens.dp(ctx, 4)));

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        masterBtn = UiTokens.pillButton(ctx, "Start Ad Protection", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
        masterBtn.setOnClickListener(v -> actions.onToggleMasterVpn());
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f);
        mLp.rightMargin = UiTokens.dp(ctx, 8);
        btnRow.addView(masterBtn, mLp);

        TextView addShortcut = UiTokens.pillButton(ctx, "+ Add App", UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD_ALT, UiTokens.BORDER_PILL);
        addShortcut.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, AddAppActivity.class)));
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(addShortcut, aLp);

        hero.addView(btnRow, UiTokens.matchWrap(UiTokens.dp(ctx, 11)));
        container.addView(hero, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // Universal mode: one switch covers every installed app.
        LinearLayout allCard = new LinearLayout(ctx);
        allCard.setOrientation(LinearLayout.HORIZONTAL);
        allCard.setGravity(Gravity.CENTER_VERTICAL);
        allCard.setBackground(UiTokens.rounded(ctx, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE, 14));
        int up = UiTokens.dp(ctx, 12);
        allCard.setPadding(up, up, up, up);

        LinearLayout allText = new LinearLayout(ctx);
        allText.setOrientation(LinearLayout.VERTICAL);
        allText.addView(UiTokens.monoLabel(ctx, "EVERY APP", 10f, UiTokens.INFO, true), UiTokens.matchWrap(0));
        allText.addView(UiTokens.editorialTitle(ctx, "Block ads everywhere", 14.5f, UiTokens.TEXT_PRIMARY),
            UiTokens.matchWrap(UiTokens.dp(ctx, 2)));
        allText.addView(UiTokens.body(ctx,
                "One switch for every installed app. Calls, banking, UPI and gov apps stay untouched.",
                11f, UiTokens.TEXT_SECONDARY), UiTokens.matchWrap(UiTokens.dp(ctx, 3)));
        LinearLayout.LayoutParams allTextLp =
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        allTextLp.rightMargin = UiTokens.dp(ctx, 10);
        allCard.addView(allText, allTextLp);

        allAppsBtn = UiTokens.pillButton(ctx, "OFF", UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD_ALT, UiTokens.BORDER_PILL);
        allAppsBtn.setMinWidth(UiTokens.dp(ctx, 64));
        allAppsBtn.setMinHeight(UiTokens.dp(ctx, 44));
        allAppsBtn.setGravity(Gravity.CENTER);
        allAppsBtn.setOnClickListener(v -> actions.onToggleAllApps(!BlockRules.isAllAppsMode(ctx)));
        allCard.addView(allAppsBtn);
        container.addView(allCard, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        // Stats row
        LinearLayout statsRow = new LinearLayout(ctx);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout c1 = makeStatCard(ctx, "Ads Blocked", true);
        LinearLayout c2 = makeStatCard(ctx, "Allowed Flows", false);
        LinearLayout.LayoutParams s1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s1Lp.rightMargin = UiTokens.dp(ctx, 5);
        LinearLayout.LayoutParams s2Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s2Lp.leftMargin = UiTokens.dp(ctx, 5);
        statsRow.addView(c1, s1Lp);
        statsRow.addView(c2, s2Lp);
        container.addView(statsRow, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        // Banking / Gov / Call safety status card
        LinearLayout safeCard = new LinearLayout(ctx);
        safeCard.setOrientation(LinearLayout.VERTICAL);
        safeCard.setBackground(UiTokens.rounded(ctx, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE, 14));
        int sp = UiTokens.dp(ctx, 11);
        safeCard.setPadding(sp, sp, sp, sp);

        TextView safeHdr = UiTokens.monoLabel(ctx, "CALLS, BANKING & GOV SHIELD", 10.5f, UiTokens.INFO, true);
        safeCard.addView(safeHdr, UiTokens.matchWrap(0));
        safetySummaryTv = UiTokens.body(ctx, "", 11.5f, UiTokens.TEXT_SECONDARY);
        safeCard.addView(safetySummaryTv, UiTokens.matchWrap(UiTokens.dp(ctx, 3)));
        container.addView(safeCard, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        container.addView(new WavyRuleView(ctx), UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // Added / Protected apps header
        LinearLayout listHdr = new LinearLayout(ctx);
        listHdr.setOrientation(LinearLayout.HORIZONTAL);
        listHdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView listTitle = UiTokens.editorialTitle(ctx, "Your Added Apps", 15f, UiTokens.TEXT_PRIMARY);
        listHdr.addView(listTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView manageLink = UiTokens.monoLabel(ctx, "MANAGE >", 10.5f, UiTokens.INFO, true);
        manageLink.setClickable(true);
        manageLink.setOnClickListener(v -> actions.onOpenAppsTab());
        listHdr.addView(manageLink);
        container.addView(listHdr, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        activeAppsList = new LinearLayout(ctx);
        activeAppsList.setOrientation(LinearLayout.VERTICAL);
        container.addView(activeAppsList, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
    }

    private LinearLayout makeStatCard(Context ctx, String label, boolean isBlocked) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 11);
        card.setPadding(p, p, p, p);

        TextView val = UiTokens.monoLabel(ctx, "0", 19f, isBlocked ? UiTokens.DANGER : UiTokens.INFO, true);
        TextView lbl = UiTokens.monoLabel(ctx, label, 10.5f, UiTokens.TEXT_SECONDARY, false);
        card.addView(val, UiTokens.matchWrap(0));
        card.addView(lbl, UiTokens.matchWrap(UiTokens.dp(ctx, 2)));
        if (isBlocked) blockedValue = val;
        else allowedValue = val;
        return card;
    }

    public void refresh() {
        Context ctx = getContext();
        boolean running = MuteAdsVpnService.isRunning.get();
        boolean paused = MuteAdsVpnService.isPausedForSensitive.get();
        boolean allMode = BlockRules.isAllAppsMode(ctx);
        Set<String> managed = BlockRules.getManagedApps(ctx);
        Set<String> prot = BlockRules.getProtectedApps(ctx);

        if (paused) {
            statusOrb.setState(StatusOrbView.STATE_PAUSED);
            statusPill.setText("PAUSED");
            statusPill.setTextColor(UiTokens.WARNING);
            statusPill.setBackground(UiTokens.dashed(ctx, UiTokens.WARNING_DIM, UiTokens.WARNING, 20));
            heroTitle.setText("Paused for Bank / Gov App");
            heroSub.setText("VPN temporarily suspended while using " + MuteAdsVpnService.getPausedReasonApp() + ".");
            masterBtn.setText("Resume Now");
            masterBtn.setTextColor(UiTokens.IVORY_INK);
            masterBtn.setBackground(UiTokens.rounded(ctx, UiTokens.WARNING, 0, 22));
        } else if (running) {
            statusOrb.setState(StatusOrbView.STATE_ACTIVE);
            statusPill.setText("ACTIVE");
            statusPill.setTextColor(UiTokens.MINT_ACTIVE);
            statusPill.setBackground(UiTokens.dashed(ctx, UiTokens.MINT_DIM, UiTokens.MINT_ACTIVE, 20));
            heroTitle.setText("Ad Protection Active");
            heroSub.setText(allMode
                ? "Filtering all user apps (calls, banks & gov apps excluded)."
                : "Actively filtering " + prot.size() + (prot.size() == 1 ? " app" : " apps")
                  + ". Phone calls & banking apps bypass VPN.");
            masterBtn.setText("Stop All Protection");
            masterBtn.setTextColor(UiTokens.DANGER);
            masterBtn.setBackground(UiTokens.rounded(ctx, UiTokens.DANGER_DIM, UiTokens.DANGER, 22));
        } else {
            statusOrb.setState(StatusOrbView.STATE_STOPPED);
            statusPill.setText("STOPPED");
            statusPill.setTextColor(UiTokens.DANGER);
            statusPill.setBackground(UiTokens.dashed(ctx, UiTokens.DANGER_DIM, UiTokens.DANGER, 20));
            heroTitle.setText("Ad Protection Stopped");
            heroSub.setText(managed.isEmpty()
                ? "Tap + Add App to select an app to protect. Idle uses 0% VPN RAM."
                : managed.size() + " app(s) added • tap Start to enable ad blocking.");
            masterBtn.setText("Start Ad Protection");
            masterBtn.setTextColor(UiTokens.IVORY_INK);
            masterBtn.setBackground(UiTokens.rounded(ctx, UiTokens.ACCENT, 0, 22));
        }

        blockedValue.setText(String.valueOf(MuteAdsVpnService.blockedCount.get()));
        allowedValue.setText(String.valueOf(MuteAdsVpnService.allowedCount.get()));

        allAppsBtn.setText(allMode ? "ON" : "OFF");
        allAppsBtn.setTextColor(allMode ? UiTokens.IVORY_INK : UiTokens.TEXT_SECONDARY);
        allAppsBtn.setBackground(UiTokens.rounded(ctx,
            allMode ? UiTokens.ACCENT : UiTokens.BG_CARD_ALT,
            allMode ? UiTokens.ACCENT : UiTokens.BORDER_PILL, 22));

        boolean autoPause = BlockRules.isSmartAutoPauseEnabled(ctx)
            && SensitiveAppWatcher.hasUsageStatsPermission(ctx);
        safetySummaryTv.setText(autoPause
            ? "Calls bypass VPN. Smart Auto-Pause suspends VPN when Banking/Gov apps open."
            : "Calls, Banking & Gov apps bypass VPN. Toggle Usage Access in Rules for auto-pause.");

        activeAppsList.removeAllViews();
        if (managed.isEmpty() && !allMode) {
            TextView empty = UiTokens.body(
                ctx, "No apps added yet. Tap + Add App to pick any app from your phone.", 11.5f, UiTokens.TEXT_MUTED
            );
            activeAppsList.addView(empty, UiTokens.matchWrap(UiTokens.dp(ctx, 4)));
            return;
        }

        for (String pkg : managed) {
            activeAppsList.addView(
                makeAppRow(ctx, pkg, allMode || prot.contains(pkg), running),
                UiTokens.matchWrap(UiTokens.dp(ctx, 6))
            );
        }
    }

    private View makeAppRow(Context ctx, String pkg, boolean appProtected, boolean vpnRunning) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 10);
        row.setPadding(p, p, p, p);
        row.setClickable(true);
        row.setOnClickListener(v -> {
            Intent i = new Intent(ctx, AppDetailActivity.class);
            i.putExtra(AppDetailActivity.EXTRA_PACKAGE, pkg);
            ctx.startActivity(i);
        });

        ImageView icon = new ImageView(ctx);
        AppCatalog.loadIconAsync(ctx, pkg, icon);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(UiTokens.dp(ctx, 36), UiTokens.dp(ctx, 36));
        iconLp.rightMargin = UiTokens.dp(ctx, 10);
        row.addView(icon, iconLp);

        LinearLayout mid = new LinearLayout(ctx);
        mid.setOrientation(LinearLayout.VERTICAL);
        AppCatalog.AppEntry entry = AppCatalog.findEntry(ctx, pkg);
        String name = entry != null ? entry.label : pkg;
        TrackerStore.AppLiveStats stats = TrackerStore.getStatsForApp(pkg);
        String stateText = (appProtected && vpnRunning) ? "ACTIVE" : (appProtected ? "READY" : "STOPPED");
        String statLine = stateText + (stats != null
            ? " • " + stats.blocked.get() + " blk / " + stats.allowed.get() + " ok"
            : " • " + pkg);

        mid.addView(UiTokens.singleLine(ctx, name, 13.5f, UiTokens.TEXT_PRIMARY, true));
        mid.addView(UiTokens.monoLabel(ctx, statLine, 10f,
            (appProtected && vpnRunning) ? UiTokens.MINT_ACTIVE : UiTokens.TEXT_MUTED, false));
        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        midLp.rightMargin = UiTokens.dp(ctx, 8);
        row.addView(mid, midLp);

        boolean activeNow = appProtected && vpnRunning;
        TextView actBtn = activeNow
            ? UiTokens.pillButton(ctx, "Stop", UiTokens.DANGER, UiTokens.DANGER_DIM, UiTokens.DANGER)
            : UiTokens.pillButton(ctx, "Start", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
        actBtn.setPadding(UiTokens.dp(ctx, 11), UiTokens.dp(ctx, 5), UiTokens.dp(ctx, 11), UiTokens.dp(ctx, 5));
        actBtn.setTextSize(11f);
        actBtn.setOnClickListener(v -> actions.onToggleSingleApp(pkg, !activeNow));
        row.addView(actBtn);
        return row;
    }
}
