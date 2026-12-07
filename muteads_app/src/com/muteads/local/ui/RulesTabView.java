package com.muteads.local.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.muteads.local.BlockRules;
import com.muteads.local.MuteAdsVpnService;
import com.muteads.local.SensitiveAppWatcher;

import java.util.Set;

/** Tab 4: Banking/Gov Auto-Pause settings, New-App Alerts, Domain Allowlist & Blocklist Rules. */
public final class RulesTabView extends ScrollView {
    public interface Actions {
        void onRulesUpdated();
        void onRerunOnboarding();
    }

    private final Actions actions;
    private final LinearLayout container;
    private Switch autoPauseSwitch;
    private TextView usagePermBtn;
    private Switch newAppSwitch;
    private Switch allAppsSwitch;
    private LinearLayout allowListBox;
    private EditText rulesInput;

    public RulesTabView(Context ctx, Actions actions) {
        super(ctx);
        this.actions = actions;
        setBackgroundColor(UiTokens.BG_PRIMARY);

        container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        addView(container, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        UiTokens.applySafeScrollInsets(this, ctx, 76);

        buildUi(ctx);
        refresh();
    }

    private void buildUi(Context ctx) {
        container.addView(UiTokens.singleLine(ctx, "Rules & Safety", 19f, UiTokens.TEXT_PRIMARY, true), UiTokens.matchWrap(0));

        // 1. Banking, UPI, Government & Call Safety Card
        LinearLayout bankCard = makeSectionCard(ctx, "Banking, UPI, Gov & Call Shield");
        autoPauseSwitch = new Switch(ctx);
        autoPauseSwitch.setText("Smart Bank & Gov Auto-Pause");
        autoPauseSwitch.setTextSize(12.5f);
        autoPauseSwitch.setTextColor(UiTokens.TEXT_PRIMARY);
        autoPauseSwitch.setOnCheckedChangeListener((b, checked) -> {
            BlockRules.setSmartAutoPauseEnabled(ctx, checked);
            MuteAdsVpnService.syncState(ctx);
            refresh();
        });
        bankCard.addView(autoPauseSwitch, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        TextView bankDesc = UiTokens.body(
            ctx,
            "When enabled with Usage Access, MuteAds pauses VPN automatically when a Banking, UPI, or Gov app opens and resumes after. Phone & WhatsApp calls always bypass.",
            11.5f, UiTokens.TEXT_SECONDARY
        );
        bankCard.addView(bankDesc, UiTokens.matchWrap(UiTokens.dp(ctx, 4)));

        usagePermBtn = UiTokens.pillButton(ctx, "Grant Usage Access", UiTokens.WARNING, UiTokens.WARNING_DIM, 0);
        usagePermBtn.setOnClickListener(v -> SensitiveAppWatcher.openUsageAccessSettings(ctx));
        bankCard.addView(usagePermBtn, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));
        container.addView(bankCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 2. App Watcher & Quick Settings
        LinearLayout watchCard = makeSectionCard(ctx, "Downloads & Automation");
        newAppSwitch = new Switch(ctx);
        newAppSwitch.setText("Alert on newly downloaded apps");
        newAppSwitch.setTextSize(12.5f);
        newAppSwitch.setTextColor(UiTokens.TEXT_PRIMARY);
        newAppSwitch.setOnCheckedChangeListener((b, checked) -> BlockRules.setNewAppAlertsEnabled(ctx, checked));
        watchCard.addView(newAppSwitch, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        allAppsSwitch = new Switch(ctx);
        allAppsSwitch.setText("Global All-Apps mode (*, banks/gov/calls excluded)");
        allAppsSwitch.setTextSize(12.5f);
        allAppsSwitch.setTextColor(UiTokens.TEXT_PRIMARY);
        allAppsSwitch.setOnCheckedChangeListener((b, checked) -> {
            BlockRules.setAllAppsMode(ctx, checked);
            MuteAdsVpnService.syncState(ctx);
            actions.onRulesUpdated();
        });
        watchCard.addView(allAppsSwitch, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        TextView tileHint = UiTokens.body(
            ctx, "Tip: Add the MuteAds Quick Settings tile in Android's shade for 1-tap Pause/Resume anytime.",
            11f, UiTokens.TEXT_MUTED
        );
        watchCard.addView(tileHint, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
        container.addView(watchCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 3. Explicit Allowlist Overrides
        LinearLayout allowCard = makeSectionCard(ctx, "Allowlisted Domains (Never Blocked)");
        allowListBox = new LinearLayout(ctx);
        allowListBox.setOrientation(LinearLayout.VERTICAL);
        allowCard.addView(allowListBox, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
        container.addView(allowCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 4. Domain Blocklist Presets & Editor
        LinearLayout rulesCard = makeSectionCard(ctx, "Blocked Ad & Tracker Domains");

        TextView addAnalyticsBtn = UiTokens.pillButton(
            ctx, "+ Add Extra Analytics & Telemetry List", UiTokens.INFO, UiTokens.INFO_DIM, 0
        );
        addAnalyticsBtn.setTextSize(11.5f);
        addAnalyticsBtn.setOnClickListener(v -> {
            for (String d : BlockRules.ANALYTICS_EXTRA_PATTERNS) {
                BlockRules.addBlockDomain(ctx, d);
            }
            rulesInput.setText(BlockRules.getPatternsText(ctx));
            MuteAdsVpnService.syncState(ctx);
            Toast.makeText(ctx, "Added extra analytics rules", Toast.LENGTH_SHORT).show();
        });
        rulesCard.addView(addAnalyticsBtn, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        rulesInput = new EditText(ctx);
        rulesInput.setTextColor(UiTokens.TEXT_PRIMARY);
        rulesInput.setTextSize(11.5f);
        rulesInput.setBackground(UiTokens.rounded(ctx, UiTokens.BG_PRIMARY, UiTokens.BORDER_SUBTLE, 9));
        int ep = UiTokens.dp(ctx, 9);
        rulesInput.setPadding(ep, ep, ep, ep);
        rulesInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        rulesInput.setMinLines(4);
        rulesInput.setMaxLines(7);
        rulesCard.addView(rulesInput, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView saveBtn = UiTokens.pillButton(ctx, "Save Rules", UiTokens.BG_PRIMARY, UiTokens.ACCENT, 0);
        saveBtn.setOnClickListener(v -> {
            BlockRules.setPatternsText(ctx, rulesInput.getText().toString());
            MuteAdsVpnService.syncState(ctx);
            actions.onRulesUpdated();
            Toast.makeText(ctx, "Saved rules", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        sLp.rightMargin = UiTokens.dp(ctx, 8);
        btnRow.addView(saveBtn, sLp);

        TextView resetBtn = UiTokens.pillButton(ctx, "Reset Defaults", UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE);
        resetBtn.setOnClickListener(v -> {
            BlockRules.setPatternsText(ctx, "");
            rulesInput.setText(BlockRules.getPatternsText(ctx));
            MuteAdsVpnService.syncState(ctx);
            Toast.makeText(ctx, "Reset to default ad-block list", Toast.LENGTH_SHORT).show();
        });
        btnRow.addView(resetBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        rulesCard.addView(btnRow, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));
        container.addView(rulesCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 5. Setup Wizard
        TextView wizardBtn = UiTokens.pillButton(
            ctx, "Run Onboarding Wizard", UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE
        );
        wizardBtn.setOnClickListener(v -> actions.onRerunOnboarding());
        container.addView(wizardBtn, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));
    }

    private LinearLayout makeSectionCard(Context ctx, String title) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 11);
        card.setPadding(p, p, p, p);
        card.addView(UiTokens.singleLine(ctx, title, 13.5f, UiTokens.TEXT_PRIMARY, true));
        return card;
    }

    public void refresh() {
        Context ctx = getContext();
        autoPauseSwitch.setChecked(BlockRules.isSmartAutoPauseEnabled(ctx));
        boolean hasUsage = SensitiveAppWatcher.hasUsageStatsPermission(ctx);
        usagePermBtn.setVisibility(hasUsage ? GONE : VISIBLE);

        newAppSwitch.setChecked(BlockRules.isNewAppAlertsEnabled(ctx));
        allAppsSwitch.setChecked(BlockRules.isAllAppsMode(ctx));

        if (rulesInput.getText().length() == 0) {
            rulesInput.setText(BlockRules.getPatternsText(ctx));
        }

        allowListBox.removeAllViews();
        Set<String> allow = BlockRules.getAllowDomains(ctx);
        if (allow.isEmpty()) {
            allowListBox.addView(
                UiTokens.singleLine(ctx, "No allowlist overrides set.", 12.5f, UiTokens.TEXT_MUTED, false)
            );
        } else {
            for (final String domain : allow) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(
                    UiTokens.singleLine(ctx, domain, 13f, UiTokens.TEXT_PRIMARY, false),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                );
                TextView rm = UiTokens.badge(ctx, "Remove", UiTokens.DANGER, UiTokens.DANGER_DIM);
                rm.setOnClickListener(v -> {
                    BlockRules.removeAllowDomain(ctx, domain);
                    MuteAdsVpnService.syncState(ctx);
                    refresh();
                });
                row.addView(rm);
                allowListBox.addView(row, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
            }
        }
    }
}
