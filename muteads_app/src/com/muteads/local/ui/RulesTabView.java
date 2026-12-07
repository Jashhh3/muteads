package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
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
    private TextView ruleCountBadge;
    private EditText rulesInput;
    private boolean updatingUi = false;

    public RulesTabView(Context ctx, Actions actions) {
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
        container.addView(UiTokens.editorialTitle(ctx, "Rules & Safety", 20f, UiTokens.TEXT_PRIMARY), UiTokens.matchWrap(0));
        container.addView(new WavyRuleView(ctx), UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        // Top Overview Info Card
        LinearLayout overviewInfo = new LinearLayout(ctx);
        overviewInfo.setOrientation(LinearLayout.VERTICAL);
        overviewInfo.setBackground(UiTokens.rounded(ctx, UiTokens.INFO_DIM, UiTokens.BORDER_PILL, 14));
        int op = UiTokens.dp(ctx, 11);
        overviewInfo.setPadding(op, op, op, op);
        overviewInfo.addView(UiTokens.monoLabel(ctx, "HOW EACH SETTING WORKS", 10.5f, UiTokens.INFO, true));
        overviewInfo.addView(
            UiTokens.body(
                ctx,
                "All filtering stays on your device. Use Bank & Gov Shield to protect payments, New-App Alerts for installs, Allowlist to unbreak an app feature, and Blocklist rules to stop specific ad or tracker domains.",
                11.5f, UiTokens.TEXT_SECONDARY
            ),
            UiTokens.matchWrap(UiTokens.dp(ctx, 3))
        );
        container.addView(overviewInfo, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        // 1. Banking, UPI, Government & Call Safety Card
        LinearLayout bankCard = makeSectionCard(ctx, "Banking, UPI, Gov & Call Shield");
        autoPauseSwitch = new Switch(ctx);
        autoPauseSwitch.setText("Smart Bank & Gov Auto-Pause");
        autoPauseSwitch.setTextSize(12.5f);
        autoPauseSwitch.setTextColor(UiTokens.TEXT_PRIMARY);
        autoPauseSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (updatingUi) return;
            BlockRules.setSmartAutoPauseEnabled(ctx, checked);
            MuteAdsVpnService.syncState(ctx);
            refresh();
        });
        bankCard.addView(autoPauseSwitch, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        bankCard.addView(
            makeInfoNote(
                ctx,
                "MEANING: Temporarily tears down MuteAds's local VPN whenever you open a Banking, UPI, or Government app (like GPay, PhonePe, SBI, or DigiLocker) and resumes once you leave. Phone and WhatsApp calls always bypass VPN traffic."
            ),
            UiTokens.matchWrap(UiTokens.dp(ctx, 5))
        );

        usagePermBtn = UiTokens.pillButton(ctx, "Grant Usage Access (Required for Auto-Pause)", UiTokens.WARNING, UiTokens.WARNING_DIM, UiTokens.WARNING);
        usagePermBtn.setTextSize(11f);
        usagePermBtn.setOnClickListener(v -> SensitiveAppWatcher.openUsageAccessSettings(ctx));
        bankCard.addView(usagePermBtn, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));
        container.addView(bankCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 2. App Watcher & Global Scope Card
        LinearLayout watchCard = makeSectionCard(ctx, "Downloads & Filtering Scope");
        newAppSwitch = new Switch(ctx);
        newAppSwitch.setText("Alert on newly downloaded apps");
        newAppSwitch.setTextSize(12.5f);
        newAppSwitch.setTextColor(UiTokens.TEXT_PRIMARY);
        newAppSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (updatingUi) return;
            BlockRules.setNewAppAlertsEnabled(ctx, checked);
        });
        watchCard.addView(newAppSwitch, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        watchCard.addView(
            makeInfoNote(
                ctx,
                "NEW APP ALERTS: Runs a single lightweight DEX scan right after you install an app and alerts you if ad SDKs are embedded. Uses zero RAM when idle."
            ),
            UiTokens.matchWrap(UiTokens.dp(ctx, 4))
        );

        allAppsSwitch = new Switch(ctx);
        allAppsSwitch.setText("Global All-Apps mode (*)");
        allAppsSwitch.setTextSize(12.5f);
        allAppsSwitch.setTextColor(UiTokens.TEXT_PRIMARY);
        allAppsSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (updatingUi) return;
            BlockRules.setAllAppsMode(ctx, checked);
            MuteAdsVpnService.syncState(ctx);
            actions.onRulesUpdated();
        });
        watchCard.addView(allAppsSwitch, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        watchCard.addView(
            makeInfoNote(
                ctx,
                "ALL-APPS MODE: Filters every third-party app instead of only apps in My Apps, while automatically excluding Phone calls, Banking, UPI, and Government apps. Tip: Add MuteAds's Quick Settings Tile for 1-tap Pause/Resume."
            ),
            UiTokens.matchWrap(UiTokens.dp(ctx, 4))
        );
        container.addView(watchCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 3. Explicit Allowlist Overrides
        LinearLayout allowCard = makeSectionCard(ctx, "Allowlisted Domains (Never Blocked)");
        allowCard.addView(
            makeInfoNote(
                ctx,
                "MEANING: Domains listed here always pass straight through even if they match a block rule. Tap any connection in Activity or App Inspector to allowlist or block it."
            ),
            UiTokens.matchWrap(UiTokens.dp(ctx, 5))
        );
        allowListBox = new LinearLayout(ctx);
        allowListBox.setOrientation(LinearLayout.VERTICAL);
        allowCard.addView(allowListBox, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
        container.addView(allowCard, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        // 4. Domain Blocklist Presets & Scrollable Editor
        LinearLayout rulesCard = new LinearLayout(ctx);
        rulesCard.setOrientation(LinearLayout.VERTICAL);
        rulesCard.setBackground(UiTokens.card(ctx));
        int rp = UiTokens.dp(ctx, 11);
        rulesCard.setPadding(rp, rp, rp, rp);

        LinearLayout rulesHdr = new LinearLayout(ctx);
        rulesHdr.setOrientation(LinearLayout.HORIZONTAL);
        rulesHdr.setGravity(Gravity.CENTER_VERTICAL);
        rulesHdr.addView(
            UiTokens.singleLine(ctx, "Blocked Ad & Tracker Domains", 13.5f, UiTokens.TEXT_PRIMARY, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        ruleCountBadge = UiTokens.dottedBadge(ctx, "0 rules", UiTokens.INFO, UiTokens.INFO_DIM, UiTokens.INFO);
        rulesHdr.addView(ruleCountBadge);
        rulesCard.addView(rulesHdr, UiTokens.matchWrap(0));

        rulesCard.addView(
            makeInfoNote(
                ctx,
                "MEANING: One domain or keyword pattern per line (matched against HTTPS SNI, HTTP Host, and Proxy CONNECT). Scroll inside the box below to view all domains, then tap Save Rules."
            ),
            UiTokens.matchWrap(UiTokens.dp(ctx, 5))
        );

        TextView addAnalyticsBtn = UiTokens.pillButton(
            ctx, "+ Add Extra Analytics & Telemetry List", UiTokens.INFO, UiTokens.INFO_DIM, UiTokens.BORDER_PILL
        );
        addAnalyticsBtn.setTextSize(11f);
        addAnalyticsBtn.setOnClickListener(v -> {
            for (String d : BlockRules.ANALYTICS_EXTRA_PATTERNS) {
                BlockRules.addBlockDomain(ctx, d);
            }
            rulesInput.setText(BlockRules.getPatternsText(ctx));
            updateRuleCount(ctx);
            MuteAdsVpnService.syncState(ctx);
            Toast.makeText(ctx, "Added extra analytics rules", Toast.LENGTH_SHORT).show();
        });
        rulesCard.addView(addAnalyticsBtn, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        rulesInput = new EditText(ctx);
        rulesInput.setTextColor(UiTokens.TEXT_PRIMARY);
        rulesInput.setTypeface(android.graphics.Typeface.MONOSPACE);
        rulesInput.setTextSize(11f);
        rulesInput.setBackground(UiTokens.rounded(ctx, 0xCC060B16, UiTokens.BORDER_SUBTLE, 10));
        int ep = UiTokens.dp(ctx, 10);
        rulesInput.setPadding(ep, ep, ep, ep);
        rulesInput.setGravity(Gravity.TOP | Gravity.START);
        rulesInput.setInputType(
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        );
        rulesInput.setHorizontallyScrolling(false);
        rulesInput.setVerticalScrollBarEnabled(true);
        rulesInput.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        rulesInput.setMovementMethod(ScrollingMovementMethod.getInstance());
        rulesInput.setMinHeight(UiTokens.dp(ctx, 130));
        rulesInput.setMaxHeight(UiTokens.dp(ctx, 185));
        // Prevent the outer ScrollView from stealing vertical drag gestures inside this editor.
        rulesInput.setOnTouchListener((v, event) -> {
            if (v.canScrollVertically(1) || v.canScrollVertically(-1)) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                }
            }
            return false;
        });
        LinearLayout.LayoutParams editorLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, UiTokens.dp(ctx, 175)
        );
        editorLp.topMargin = UiTokens.dp(ctx, 8);
        rulesCard.addView(rulesInput, editorLp);

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView saveBtn = UiTokens.pillButton(ctx, "Save Rules", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
        saveBtn.setOnClickListener(v -> {
            BlockRules.setPatternsText(ctx, rulesInput.getText().toString());
            updateRuleCount(ctx);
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
            updateRuleCount(ctx);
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

    private LinearLayout makeInfoNote(Context ctx, String text) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(UiTokens.rounded(ctx, 0x8015233D, UiTokens.BORDER_SUBTLE, 9));
        int p = UiTokens.dp(ctx, 8);
        box.setPadding(p, p, p, p);
        box.addView(UiTokens.body(ctx, text, 10.5f, UiTokens.TEXT_SECONDARY));
        return box;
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

    private void updateRuleCount(Context ctx) {
        if (ruleCountBadge != null) {
            ruleCountBadge.setText(BlockRules.getPatterns(ctx).size() + " rules");
        }
    }

    public void refresh() {
        Context ctx = getContext();
        updatingUi = true;
        try {
            autoPauseSwitch.setChecked(BlockRules.isSmartAutoPauseEnabled(ctx));
            boolean hasUsage = SensitiveAppWatcher.hasUsageStatsPermission(ctx);
            usagePermBtn.setVisibility(hasUsage ? GONE : VISIBLE);

            newAppSwitch.setChecked(BlockRules.isNewAppAlertsEnabled(ctx));
            allAppsSwitch.setChecked(BlockRules.isAllAppsMode(ctx));

            if (!rulesInput.hasFocus() && rulesInput.getText().length() == 0) {
                rulesInput.setText(BlockRules.getPatternsText(ctx));
            }
            updateRuleCount(ctx);
        } finally {
            updatingUi = false;
        }

        allowListBox.removeAllViews();
        Set<String> allow = BlockRules.getAllowDomains(ctx);
        if (allow.isEmpty()) {
            allowListBox.addView(
                UiTokens.singleLine(ctx, "No allowlist overrides set.", 11.5f, UiTokens.TEXT_MUTED, false)
            );
        } else {
            for (final String domain : allow) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(
                    UiTokens.monoLabel(ctx, domain, 11.5f, UiTokens.TEXT_PRIMARY, false),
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
