package com.muteads.local.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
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
import com.muteads.local.data.ApkTrackerScanner;
import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.TrackerStore;

import java.util.Set;

/** Tab 2: Clean workspace displaying ONLY user-added apps + prominent "+ Add App" CTA. */
public final class AppsTabView extends ScrollView {
    public interface Actions {
        void onToggleAppProtection(String pkg, boolean enable);
    }

    private final Actions actions;
    private final LinearLayout container;
    private final LinearLayout listBox;
    private TextView countSubTv;

    public AppsTabView(Context ctx, Actions actions) {
        super(ctx);
        this.actions = actions;
        setBackgroundColor(Color.TRANSPARENT);

        container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        addView(container, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        UiTokens.applySafeScrollInsets(this, ctx, 76);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(UiTokens.editorialTitle(ctx, "My Apps", 20f, UiTokens.TEXT_PRIMARY));
        countSubTv = UiTokens.monoLabel(ctx, "ADDED APPS ONLY", 10.5f, UiTokens.TEXT_SECONDARY, false);
        titleCol.addView(countSubTv, UiTokens.matchWrap(UiTokens.dp(ctx, 2)));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.rightMargin = UiTokens.dp(ctx, 10);
        hdr.addView(titleCol, tLp);

        TextView addBtn = UiTokens.pillButton(ctx, "+ Add App", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
        addBtn.setPadding(UiTokens.dp(ctx, 12), UiTokens.dp(ctx, 7), UiTokens.dp(ctx, 12), UiTokens.dp(ctx, 7));
        addBtn.setTextSize(11.5f);
        addBtn.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, AddAppActivity.class)));
        hdr.addView(addBtn);

        container.addView(hdr, UiTokens.matchWrap(0));
        container.addView(new WavyRuleView(ctx), UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        listBox = new LinearLayout(ctx);
        listBox.setOrientation(LinearLayout.VERTICAL);
        container.addView(listBox, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        refresh();
    }

    public void refresh() {
        Context ctx = getContext();
        listBox.removeAllViews();

        Set<String> managed = BlockRules.getManagedApps(ctx);
        Set<String> prot = BlockRules.getProtectedApps(ctx);
        boolean vpnUp = MuteAdsVpnService.isRunning.get();
        countSubTv.setText(managed.size() + " added • " + (vpnUp ? prot.size() + " active" : "VPN stopped"));

        if (managed.isEmpty()) {
            LinearLayout empty = new LinearLayout(ctx);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setBackground(UiTokens.card(ctx));
            int p = UiTokens.dp(ctx, 16);
            empty.setPadding(p, p, p, p);

            empty.addView(UiTokens.singleLine(ctx, "No Apps Added Yet", 15f, UiTokens.TEXT_PRIMARY, true));
            TextView msg = UiTokens.body(
                ctx,
                "Tap + Add App to pick any installed, hidden, or system app, inspect what it tracks, and control ad protection individually.",
                12f, UiTokens.TEXT_SECONDARY
            );
            msg.setGravity(Gravity.CENTER);
            empty.addView(msg, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

            TextView cta = UiTokens.pillButton(ctx, "+ Add App From Device", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
            cta.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, AddAppActivity.class)));
            empty.addView(cta, UiTokens.matchWrap(UiTokens.dp(ctx, 12)));

            listBox.addView(empty, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));
            return;
        }

        for (String pkg : managed) {
            listBox.addView(makeAppCard(ctx, pkg, prot.contains(pkg), vpnUp), UiTokens.matchWrap(UiTokens.dp(ctx, 8)));
        }
    }

    private View makeAppCard(Context ctx, String pkg, boolean isProtected, boolean vpnUp) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 11);
        card.setPadding(p, p, p, p);
        card.setClickable(true);
        card.setOnClickListener(v -> {
            Intent i = new Intent(ctx, AppDetailActivity.class);
            i.putExtra(AppDetailActivity.EXTRA_PACKAGE, pkg);
            ctx.startActivity(i);
        });

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView icon = new ImageView(ctx);
        AppCatalog.loadIconAsync(ctx, pkg, icon);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(UiTokens.dp(ctx, 36), UiTokens.dp(ctx, 36));
        iconLp.rightMargin = UiTokens.dp(ctx, 10);
        top.addView(icon, iconLp);

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        AppCatalog.AppEntry entry = AppCatalog.findEntry(ctx, pkg);
        String name = entry != null ? entry.label : pkg;
        info.addView(UiTokens.singleLine(ctx, name, 14f, UiTokens.TEXT_PRIMARY, true));
        info.addView(UiTokens.singleLine(ctx, pkg, 11f, UiTokens.TEXT_MUTED, false));
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.rightMargin = UiTokens.dp(ctx, 8);
        top.addView(info, infoLp);

        String badgeLabel = (isProtected && vpnUp) ? "ACTIVE" : (isProtected ? "READY" : "STOPPED");
        int badgeFg = (isProtected && vpnUp) ? UiTokens.MINT_ACTIVE : (isProtected ? UiTokens.INFO : UiTokens.TEXT_MUTED);
        int badgeBg = (isProtected && vpnUp) ? UiTokens.MINT_DIM : (isProtected ? UiTokens.INFO_DIM : UiTokens.BG_CARD_ALT);
        top.addView(UiTokens.dottedBadge(ctx, badgeLabel, badgeFg, badgeBg, badgeFg));
        card.addView(top, UiTokens.matchWrap(0));

        // Footer bar: tracker summary + Start/Stop button
        LinearLayout bot = new LinearLayout(ctx);
        bot.setOrientation(LinearLayout.HORIZONTAL);
        bot.setGravity(Gravity.CENTER_VERTICAL);

        ApkTrackerScanner.ScanResult cached = ApkTrackerScanner.getCached(ctx, pkg);
        TrackerStore.AppLiveStats live = TrackerStore.getStatsForApp(pkg);
        String summary;
        if (cached != null) {
            summary = cached.adSdks.size() + " Ads • " + cached.analyticsSdks.size() + " Trackers";
        } else {
            summary = "Tap to scan trackers";
        }
        if (live != null && live.blocked.get() > 0) {
            summary += " • " + live.blocked.get() + " blk";
        }

        TextView sumTv = UiTokens.monoLabel(ctx, summary, 10f, UiTokens.TEXT_SECONDARY, false);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sumLp.rightMargin = UiTokens.dp(ctx, 8);
        bot.addView(sumTv, sumLp);

        boolean activeNow = isProtected && vpnUp;
        TextView toggleBtn = activeNow
            ? UiTokens.pillButton(ctx, "Stop Protection", UiTokens.DANGER, UiTokens.DANGER_DIM, UiTokens.DANGER)
            : UiTokens.pillButton(ctx, "Start Protection", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
        toggleBtn.setTextSize(11f);
        toggleBtn.setPadding(UiTokens.dp(ctx, 10), UiTokens.dp(ctx, 5), UiTokens.dp(ctx, 10), UiTokens.dp(ctx, 5));
        toggleBtn.setOnClickListener(v -> actions.onToggleAppProtection(pkg, !activeNow));
        bot.addView(toggleBtn);

        card.addView(bot, UiTokens.matchWrap(UiTokens.dp(ctx, 9)));
        return card;
    }
}
