package com.muteads.local;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.VpnService;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.muteads.local.data.AppCatalog;
import com.muteads.local.data.AppSafetyClassifier;
import com.muteads.local.ui.SkyBackdropView;
import com.muteads.local.ui.UiTokens;
import com.muteads.local.ui.WavyRuleView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Device app picker displaying User, Hidden, System, and All packages with Search & Prev/Next paging. */
public class AddAppActivity extends Activity {
    private static final int TAB_USER = 0;
    private static final int TAB_HIDDEN = 1;
    private static final int TAB_SYSTEM = 2;
    private static final int TAB_ALL = 3;
    private static final int PAGE_SIZE = 30;
    private static final int REQ_VPN = 77;

    private final TextView[] filterChips = new TextView[4];
    private LinearLayout listBox;
    private ProgressBar loadingBar;
    private TextView summaryTv;
    private TextView pageInfoTv;
    private TextView prevBtn;
    private TextView nextBtn;
    private ScrollView scrollView;

    private List<AppCatalog.AppEntry> allApps = new ArrayList<>();
    private final List<AppCatalog.AppEntry> filteredApps = new ArrayList<>();
    private int activeFilter = TAB_USER;
    private int currentPage = 0;
    private String searchQuery = "";
    private String pendingProtectPkg = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        loadCatalog();
    }

    private void buildUi() {
        scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(root, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT
        ));
        UiTokens.applySafeScrollInsets(scrollView, this, 28);

        // Top Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView backBtn = UiTokens.pillButton(this, "< Back", UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE);
        backBtn.setTextSize(11.5f);
        backBtn.setPadding(UiTokens.dp(this, 10), UiTokens.dp(this, 6), UiTokens.dp(this, 10), UiTokens.dp(this, 6));
        backBtn.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bLp.rightMargin = UiTokens.dp(this, 10);
        topBar.addView(backBtn, bLp);

        LinearLayout hdrText = new LinearLayout(this);
        hdrText.setOrientation(LinearLayout.VERTICAL);
        hdrText.addView(UiTokens.editorialTitle(this, "Add App", 19f, UiTokens.TEXT_PRIMARY));
        summaryTv = UiTokens.monoLabel(this, "LOADING PACKAGES...", 10f, UiTokens.TEXT_SECONDARY, false);
        hdrText.addView(summaryTv);
        topBar.addView(hdrText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(topBar, UiTokens.matchWrap(0));
        root.addView(new WavyRuleView(this), UiTokens.matchWrap(UiTokens.dp(this, 6)));

        loadingBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loadingBar.setIndeterminate(true);
        root.addView(loadingBar, UiTokens.matchWrap(UiTokens.dp(this, 8)));

        // Search input
        EditText search = new EditText(this);
        search.setHint("Search app name or package...");
        search.setHintTextColor(UiTokens.TEXT_MUTED);
        search.setTextColor(UiTokens.TEXT_PRIMARY);
        search.setTextSize(12f);
        search.setSingleLine(true);
        search.setBackground(UiTokens.rounded(this, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE, 10));
        int sp = UiTokens.dp(this, 10);
        search.setPadding(sp, UiTokens.dp(this, 8), sp, UiTokens.dp(this, 8));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                currentPage = 0;
                applyFilterAndRender();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        root.addView(search, UiTokens.matchWrap(UiTokens.dp(this, 8)));

        // Filter Chips: User | Hidden | System | All
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] chipLabels = {"User", "Hidden", "System", "All"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView chip = UiTokens.pillButton(this, chipLabels[i], UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE);
            chip.setTextSize(11f);
            chip.setPadding(UiTokens.dp(this, 8), UiTokens.dp(this, 6), UiTokens.dp(this, 8), UiTokens.dp(this, 6));
            chip.setOnClickListener(v -> {
                activeFilter = idx;
                currentPage = 0;
                updateChips();
                applyFilterAndRender();
            });
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) cLp.rightMargin = UiTokens.dp(this, 6);
            chipRow.addView(chip, cLp);
            filterChips[i] = chip;
        }
        root.addView(chipRow, UiTokens.matchWrap(UiTokens.dp(this, 8)));

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox, UiTokens.matchWrap(UiTokens.dp(this, 10)));

        // Prev / Page / Next pagination bar
        LinearLayout pager = new LinearLayout(this);
        pager.setOrientation(LinearLayout.HORIZONTAL);
        pager.setGravity(Gravity.CENTER_VERTICAL);
        pager.setBackground(UiTokens.card(this));
        int pp = UiTokens.dp(this, 8);
        pager.setPadding(pp, pp, pp, pp);

        prevBtn = UiTokens.pillButton(this, "< Prev", UiTokens.TEXT_PRIMARY, UiTokens.BG_CARD_ALT, UiTokens.BORDER_SUBTLE);
        prevBtn.setTextSize(11.5f);
        prevBtn.setPadding(UiTokens.dp(this, 12), UiTokens.dp(this, 6), UiTokens.dp(this, 12), UiTokens.dp(this, 6));
        prevBtn.setOnClickListener(v -> {
            if (currentPage > 0) {
                currentPage--;
                renderPage();
                scrollView.smoothScrollTo(0, 0);
            }
        });

        pageInfoTv = UiTokens.singleLine(this, "Page 1 of 1", 11.5f, UiTokens.TEXT_SECONDARY, true);
        pageInfoTv.setGravity(Gravity.CENTER);

        nextBtn = UiTokens.pillButton(this, "Next >", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
        nextBtn.setTextSize(11.5f);
        nextBtn.setPadding(UiTokens.dp(this, 12), UiTokens.dp(this, 6), UiTokens.dp(this, 12), UiTokens.dp(this, 6));
        nextBtn.setOnClickListener(v -> {
            int maxPage = Math.max(0, (filteredApps.size() - 1) / PAGE_SIZE);
            if (currentPage < maxPage) {
                currentPage++;
                renderPage();
                scrollView.smoothScrollTo(0, 0);
            }
        });

        pager.addView(prevBtn);
        pager.addView(pageInfoTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pager.addView(nextBtn);
        root.addView(pager, UiTokens.matchWrap(UiTokens.dp(this, 14)));

        FrameLayout shell = new FrameLayout(this);
        SkyBackdropView bg = new SkyBackdropView(this);
        bg.setActiveGlow(MuteAdsVpnService.isRunning.get());
        shell.addView(bg, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        shell.addView(scrollView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(shell);
        updateChips();
    }

    private void updateChips() {
        for (int i = 0; i < 4; i++) {
            boolean active = (i == activeFilter);
            filterChips[i].setTextColor(active ? UiTokens.ACCENT : UiTokens.TEXT_SECONDARY);
            filterChips[i].setBackground(UiTokens.rounded(
                this, active ? UiTokens.ACCENT_DIM : UiTokens.BG_CARD,
                active ? UiTokens.ACCENT : UiTokens.BORDER_SUBTLE, 10
            ));
        }
    }

    private void loadCatalog() {
        List<AppCatalog.AppEntry> cached = AppCatalog.getCachedCatalog();
        if (!cached.isEmpty()) {
            allApps = cached;
            loadingBar.setVisibility(View.GONE);
            applyFilterAndRender();
            return;
        }
        AppCatalog.loadAllAsync(this, new AppCatalog.ScanProgressListener() {
            @Override
            public void onProgress(int scanned, int total, int userCount, int hiddenOrSystemCount) {
                summaryTv.setText("Loading " + scanned + " / " + total + " packages...");
            }

            @Override
            public void onComplete(List<AppCatalog.AppEntry> entries) {
                allApps = entries;
                loadingBar.setVisibility(View.GONE);
                applyFilterAndRender();
            }
        });
    }

    private void applyFilterAndRender() {
        filteredApps.clear();
        for (AppCatalog.AppEntry e : allApps) {
            if (activeFilter == TAB_USER && (e.isSystem || e.isHidden)) continue;
            if (activeFilter == TAB_HIDDEN && !e.isHidden) continue;
            if (activeFilter == TAB_SYSTEM && !e.isSystem) continue;

            if (!searchQuery.isEmpty()
                && !e.label.toLowerCase(Locale.ROOT).contains(searchQuery)
                && !e.packageName.toLowerCase(Locale.ROOT).contains(searchQuery)) {
                continue;
            }
            filteredApps.add(e);
        }
        summaryTv.setText(filteredApps.size() + " matching • " + allApps.size() + " total on phone");
        renderPage();
    }

    private void renderPage() {
        listBox.removeAllViews();
        if (filteredApps.isEmpty()) {
            listBox.addView(UiTokens.body(this, "No matching apps in this category.", 13f, UiTokens.TEXT_MUTED));
            pageInfoTv.setText("0 results");
            prevBtn.setAlpha(0.4f);
            nextBtn.setAlpha(0.4f);
            return;
        }

        int totalPages = (filteredApps.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        if (currentPage >= totalPages) currentPage = totalPages - 1;
        int start = currentPage * PAGE_SIZE;
        int end = Math.min(filteredApps.size(), start + PAGE_SIZE);

        for (int i = start; i < end; i++) {
            listBox.addView(makeRow(filteredApps.get(i)), UiTokens.matchWrap(UiTokens.dp(this, 8)));
        }

        pageInfoTv.setText("Page " + (currentPage + 1) + " of " + totalPages + " (" + (start + 1) + "-" + end + ")");
        prevBtn.setAlpha(currentPage > 0 ? 1f : 0.4f);
        nextBtn.setAlpha(currentPage < totalPages - 1 ? 1f : 0.4f);
    }

    private View makeRow(AppCatalog.AppEntry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(UiTokens.card(this));
        int p = UiTokens.dp(this, 10);
        row.setPadding(p, p, p, p);
        row.setClickable(true);
        row.setOnClickListener(v -> {
            Intent i = new Intent(this, AppDetailActivity.class);
            i.putExtra(AppDetailActivity.EXTRA_PACKAGE, entry.packageName);
            startActivity(i);
        });

        ImageView icon = new ImageView(this);
        AppCatalog.loadIconAsync(this, entry.packageName, icon);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(UiTokens.dp(this, 36), UiTokens.dp(this, 36));
        iLp.rightMargin = UiTokens.dp(this, 10);
        row.addView(icon, iLp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(UiTokens.singleLine(this, entry.label, 13.5f, UiTokens.TEXT_PRIMARY, true));
        mid.addView(UiTokens.singleLine(this, entry.packageName, 10.5f, UiTokens.TEXT_MUTED, false));

        String safetyTag = AppSafetyClassifier.badgeText(entry.safety);
        if (!safetyTag.isEmpty() || entry.isHidden) {
            LinearLayout tagRow = new LinearLayout(this);
            tagRow.setOrientation(LinearLayout.HORIZONTAL);
            if (!safetyTag.isEmpty()) {
                TextView sb = UiTokens.badge(this, safetyTag, UiTokens.WARNING, UiTokens.WARNING_DIM);
                tagRow.addView(sb);
            }
            if (entry.isHidden) {
                TextView hb = UiTokens.badge(this, "Hidden", UiTokens.INFO, UiTokens.INFO_DIM);
                LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                );
                if (!safetyTag.isEmpty()) hLp.leftMargin = UiTokens.dp(this, 5);
                tagRow.addView(hb, hLp);
            }
            mid.addView(tagRow, UiTokens.matchWrap(UiTokens.dp(this, 3)));
        }

        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        midLp.rightMargin = UiTokens.dp(this, 8);
        row.addView(mid, midLp);

        boolean added = BlockRules.isAppManaged(this, entry.packageName);
        if (added) {
            TextView addedBadge = UiTokens.dottedBadge(this, "Added", UiTokens.MINT_ACTIVE, UiTokens.MINT_DIM, UiTokens.MINT_ACTIVE);
            row.addView(addedBadge);
        } else if (AppSafetyClassifier.isSensitive(entry.safety)) {
            TextView safeBtn = UiTokens.pillButton(this, "Safe Shield", UiTokens.WARNING, UiTokens.WARNING_DIM, UiTokens.WARNING);
            safeBtn.setTextSize(10.5f);
            safeBtn.setPadding(UiTokens.dp(this, 9), UiTokens.dp(this, 5), UiTokens.dp(this, 9), UiTokens.dp(this, 5));
            safeBtn.setOnClickListener(v -> confirmSensitiveAdd(entry));
            row.addView(safeBtn);
        } else {
            TextView addBtn = UiTokens.pillButton(this, "+ Add", UiTokens.IVORY_INK, UiTokens.ACCENT, 0);
            addBtn.setTextSize(11f);
            addBtn.setPadding(UiTokens.dp(this, 10), UiTokens.dp(this, 5), UiTokens.dp(this, 10), UiTokens.dp(this, 5));
            addBtn.setOnClickListener(v -> addAndProtect(entry.packageName));
            row.addView(addBtn);
        }

        return row;
    }

    private void confirmSensitiveAdd(AppCatalog.AppEntry entry) {
        new AlertDialog.Builder(this)
            .setTitle("Sensitive App Detected")
            .setMessage(entry.label + " is classified as " + AppSafetyClassifier.badgeText(entry.safety)
                + ".\n\nBanking, UPI, Government, and Calling apps work best outside the VPN and rarely have ads. Do you want to inspect its trackers instead?")
            .setPositiveButton("Inspect Only", (d, w) -> {
                Intent i = new Intent(this, AppDetailActivity.class);
                i.putExtra(AppDetailActivity.EXTRA_PACKAGE, entry.packageName);
                startActivity(i);
            })
            .setNeutralButton("Add Anyway", (d, w) -> addAndProtect(entry.packageName))
            .setNegativeButton("Keep Safe", null)
            .show();
    }

    private void addAndProtect(String pkg) {
        BlockRules.addManagedApp(this, pkg, true);
        if (VpnService.prepare(this) != null) {
            pendingProtectPkg = pkg;
            startActivityForResult(VpnService.prepare(this), REQ_VPN);
        } else {
            Intent i = new Intent(this, MuteAdsVpnService.class);
            i.setAction(MuteAdsVpnService.ACTION_START);
            startForegroundService(i);
        }
        Toast.makeText(this, "Added to My Apps: " + pkg, Toast.LENGTH_SHORT).show();
        renderPage();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK && pendingProtectPkg != null) {
            Intent i = new Intent(this, MuteAdsVpnService.class);
            i.setAction(MuteAdsVpnService.ACTION_START);
            startForegroundService(i);
            pendingProtectPkg = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!filteredApps.isEmpty()) {
            renderPage();
        }
    }
}
