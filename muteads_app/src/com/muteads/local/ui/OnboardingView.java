package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.muteads.local.BlockRules;
import com.muteads.local.SensitiveAppWatcher;
import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.AppSafetyClassifier;

import java.util.List;

/** 3-step first-launch setup wizard with Next flow and live package discovery. */
public final class OnboardingView extends ScrollView {
    public interface Callback {
        void onRequestVpnPermissionAndFinish();
        void onSkipOnboarding();
    }

    private final Callback callback;
    private final LinearLayout content;
    private int step = 0;

    private TextView stepBadge;
    private TextView titleTv;
    private TextView subtitleTv;
    private LinearLayout cardBox;
    private TextView leftBtn;
    private TextView rightBtn;

    private ProgressBar scanBar;
    private TextView scanProgressTv;
    private TextView scanSummaryTv;
    private boolean scanFinished = false;
    private int foundTotal = 0;
    private int foundUser = 0;
    private int foundHiddenSys = 0;
    private int foundBankGov = 0;

    public OnboardingView(Context ctx, Callback callback) {
        super(ctx);
        this.callback = callback;
        setBackgroundColor(Color.TRANSPARENT);
        setFillViewport(true);

        content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        UiTokens.applySafeScrollInsets(this, ctx, 28);

        buildSkeleton();
        renderStep();
    }

    private void buildSkeleton() {
        Context ctx = getContext();
        LinearLayout topHdr = new LinearLayout(ctx);
        topHdr.setOrientation(LinearLayout.HORIZONTAL);
        topHdr.setGravity(Gravity.CENTER_VERTICAL);
        StatusOrbView orb = new StatusOrbView(ctx);
        orb.setState(StatusOrbView.STATE_ACTIVE);
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        oLp.rightMargin = UiTokens.dp(ctx, 8);
        topHdr.addView(orb, oLp);

        stepBadge = UiTokens.dottedBadge(ctx, "STEP 1 OF 3", UiTokens.INFO, UiTokens.INFO_DIM, UiTokens.INFO);
        topHdr.addView(stepBadge);
        content.addView(topHdr, UiTokens.matchWrap(0));

        titleTv = new TextView(ctx);
        titleTv.setTextSize(22f);
        titleTv.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        titleTv.setTextColor(UiTokens.TEXT_PRIMARY);
        content.addView(titleTv, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        subtitleTv = UiTokens.body(ctx, "", 12.5f, UiTokens.TEXT_SECONDARY);
        content.addView(subtitleTv, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        content.addView(new WavyRuleView(ctx), UiTokens.matchWrap(UiTokens.dp(ctx, 10)));

        cardBox = new LinearLayout(ctx);
        cardBox.setOrientation(LinearLayout.VERTICAL);
        cardBox.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 12);
        cardBox.setPadding(p, p, p, p);
        content.addView(cardBox, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        LinearLayout navRow = new LinearLayout(ctx);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setGravity(Gravity.CENTER_VERTICAL);

        leftBtn = UiTokens.pillButton(ctx, "Skip", UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE);
        rightBtn = UiTokens.pillButton(ctx, "Next", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);

        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lpLeft.rightMargin = UiTokens.dp(ctx, 8);
        LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        lpRight.leftMargin = UiTokens.dp(ctx, 8);

        navRow.addView(leftBtn, lpLeft);
        navRow.addView(rightBtn, lpRight);
        content.addView(navRow, UiTokens.matchWrap(UiTokens.dp(ctx, 14)));
    }

    private void renderStep() {
        Context ctx = getContext();
        cardBox.removeAllViews();

        if (step == 0) {
            stepBadge.setText("STEP 1 OF 3 • WELCOME");
            titleTv.setText("Meet MuteAds");
            subtitleTv.setText("Block intrusive ad networks and inspect embedded trackers per app — without root or slowing down your phone.");

            addBullet("Clean Per-App Control", "Only apps you add via + Add App are filtered. Turn protection on or off for any app anytime.");
            addBullet("Calls, Banking & Gov Safe", "Phone/WhatsApp calls, Banking, UPI, and Government apps stay completely untouched by default.");
            addBullet("Anti-Adblock Bypass", "Built-in hybrid TUN + HTTP 403 proxy keeps video streaming smooth without triggering blocker dialogs.");

            leftBtn.setText("Skip");
            leftBtn.setOnClickListener(v -> callback.onSkipOnboarding());
            rightBtn.setText("Next");
            rightBtn.setOnClickListener(v -> {
                step = 1;
                renderStep();
                startPackageScan();
            });
        } else if (step == 1) {
            stepBadge.setText("STEP 2 OF 3 • DEVICE SCAN");
            titleTv.setText("Loading Installed Packages");
            subtitleTv.setText("Discovering user, hidden, and system apps on your phone and marking Banking, UPI, and Government apps as protected.");

            scanProgressTv = UiTokens.singleLine(ctx, "Preparing scanner...", 14f, UiTokens.TEXT_PRIMARY, true);
            cardBox.addView(scanProgressTv, UiTokens.matchWrap(0));

            scanBar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
            scanBar.setIndeterminate(false);
            scanBar.setMax(100);
            scanBar.setProgress(10);
            cardBox.addView(scanBar, UiTokens.matchWrap(UiTokens.dp(ctx, 12)));

            scanSummaryTv = UiTokens.body(ctx, "Scanning package metadata...", 13f, UiTokens.TEXT_SECONDARY);
            cardBox.addView(scanSummaryTv, UiTokens.matchWrap(UiTokens.dp(ctx, 12)));

            leftBtn.setText("Back");
            leftBtn.setOnClickListener(v -> {
                step = 0;
                renderStep();
            });
            rightBtn.setText(scanFinished ? "Next" : "Scanning...");
            rightBtn.setAlpha(scanFinished ? 1f : 0.6f);
            rightBtn.setOnClickListener(v -> {
                if (scanFinished) {
                    step = 2;
                    renderStep();
                }
            });
        } else {
            stepBadge.setText("STEP 3 OF 3 • READY");
            titleTv.setText("Safety & VPN Setup");
            subtitleTv.setText("MuteAds uses Android's local on-device VPN solely for the apps you add. Nothing leaves your phone.");

            addBullet("Added Apps Ready", BlockRules.getManagedApps(ctx).size() + " app(s) currently in your workspace. Use + Add App anytime to add more.");

            boolean hasUsage = SensitiveAppWatcher.hasUsageStatsPermission(ctx);
            addBullet(
                "Smart Bank & Gov Auto-Pause",
                hasUsage
                    ? "Usage Access is granted: MuteAds auto-pauses whenever you open a Banking or Government app."
                    : "Optional: Grant Usage Access in Rules later so MuteAds auto-pauses when Banking/Gov apps open, or use our 1-tap Quick Settings Tile."
            );

            if (!hasUsage) {
                TextView grantBtn = UiTokens.pillButton(
                    ctx, "Grant Usage Access (Optional)", UiTokens.WARNING, UiTokens.WARNING_DIM, 0
                );
                grantBtn.setOnClickListener(v -> SensitiveAppWatcher.openUsageAccessSettings(ctx));
                cardBox.addView(grantBtn, UiTokens.matchWrap(UiTokens.dp(ctx, 10)));
            }

            leftBtn.setText("Back");
            leftBtn.setOnClickListener(v -> {
                step = 1;
                renderStep();
            });
            rightBtn.setText("Start MuteAds");
            rightBtn.setAlpha(1f);
            rightBtn.setOnClickListener(v -> callback.onRequestVpnPermissionAndFinish());
        }
    }

    private void addBullet(String heading, String desc) {
        Context ctx = getContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(UiTokens.rounded(ctx, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE, 10));
        int pad = UiTokens.dp(ctx, 10);
        box.setPadding(pad, pad, pad, pad);

        TextView h = UiTokens.singleLine(ctx, heading, 13f, UiTokens.TEXT_PRIMARY, true);
        TextView d = UiTokens.body(ctx, desc, 11.5f, UiTokens.TEXT_SECONDARY);
        box.addView(h, UiTokens.matchWrap(0));
        box.addView(d, UiTokens.matchWrap(UiTokens.dp(ctx, 3)));
        cardBox.addView(box, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));
    }

    private void startPackageScan() {
        scanFinished = false;
        AppCatalog.loadAllAsync(getContext(), new AppCatalog.ScanProgressListener() {
            @Override
            public void onProgress(int scanned, int total, int userCount, int hiddenOrSystemCount) {
                foundTotal = total;
                foundUser = userCount;
                foundHiddenSys = hiddenOrSystemCount;
                if (step != 1 || scanBar == null) return;
                int pct = total > 0 ? Math.min(100, (scanned * 100) / total) : 50;
                scanBar.setProgress(pct);
                scanProgressTv.setText("Loaded " + scanned + " / " + total + " packages");
                scanSummaryTv.setText("User apps: " + userCount + "  •  System & hidden: " + hiddenOrSystemCount);
            }

            @Override
            public void onComplete(List<AppCatalog.AppEntry> entries) {
                scanFinished = true;
                foundBankGov = 0;
                int user = 0;
                int hidSys = 0;
                for (AppCatalog.AppEntry e : entries) {
                    if (!e.isSystem && !e.isHidden) user++;
                    else hidSys++;
                    if (e.safety == AppSafetyClassifier.SafetyCategory.BANK_PAYMENT
                        || e.safety == AppSafetyClassifier.SafetyCategory.GOVERNMENT) {
                        foundBankGov++;
                    }
                }
                foundTotal = entries.size();
                foundUser = user;
                foundHiddenSys = hidSys;
                if (step == 1 && scanBar != null) {
                    scanBar.setProgress(100);
                    scanProgressTv.setText("Scan complete • " + foundTotal + " apps indexed");
                    scanSummaryTv.setText(
                        "User apps: " + foundUser
                        + "\nSystem & hidden packages: " + foundHiddenSys
                        + "\nBank / Gov apps safely flagged: " + foundBankGov
                    );
                    rightBtn.setText("Next");
                    rightBtn.setAlpha(1f);
                }
            }
        });
    }
}
