package com.muteads.local.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.muteads.local.AppDetailActivity;
import com.muteads.local.BlockRules;
import com.muteads.local.MuteAdsVpnService;
import com.muteads.local.data.TrackerStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Tab 3: Real-time per-app blocked and allowed tracker stream with tap-to-override. */
public final class ActivityTabView extends ScrollView {
    private static final int FILTER_ALL = 0;
    private static final int FILTER_BLOCKED = 1;
    private static final int FILTER_ALLOWED = 2;

    private final LinearLayout container;
    private final LinearLayout feedBox;
    private final EditText searchInput;
    private final TextView[] chips = new TextView[3];
    private TrafficGraphView graphView;
    private TextView graphStatsTv;
    private TextView blockRateBadge;
    private int filterMode = FILTER_ALL;
    private String query = "";
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    public ActivityTabView(Context ctx) {
        super(ctx);
        setBackgroundColor(Color.TRANSPARENT);

        container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        addView(container, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        UiTokens.applySafeScrollInsets(this, ctx, 76);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.addView(
            UiTokens.editorialTitle(ctx, "Activity", 20f, UiTokens.TEXT_PRIMARY),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        TextView clearBtn = UiTokens.pillButton(ctx, "Clear", UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE);
        clearBtn.setPadding(UiTokens.dp(ctx, 10), UiTokens.dp(ctx, 5), UiTokens.dp(ctx, 10), UiTokens.dp(ctx, 5));
        clearBtn.setTextSize(11f);
        clearBtn.setOnClickListener(v -> {
            TrackerStore.clearAll();
            MuteAdsVpnService.blockedCount.set(0);
            MuteAdsVpnService.allowedCount.set(0);
            refresh();
        });
        hdr.addView(clearBtn);
        container.addView(hdr, UiTokens.matchWrap(0));

        // Live Stacked Bar Traffic Graph Card
        LinearLayout graphCard = new LinearLayout(ctx);
        graphCard.setOrientation(LinearLayout.VERTICAL);
        graphCard.setBackground(UiTokens.card(ctx));
        int gp = UiTokens.dp(ctx, 11);
        graphCard.setPadding(gp, gp, gp, gp);

        LinearLayout gHdr = new LinearLayout(ctx);
        gHdr.setOrientation(LinearLayout.HORIZONTAL);
        gHdr.setGravity(Gravity.CENTER_VERTICAL);
        gHdr.addView(
            UiTokens.singleLine(ctx, "Live Traffic (10s intervals)", 12.5f, UiTokens.TEXT_PRIMARY, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        blockRateBadge = UiTokens.dottedBadge(ctx, "0% blocked", UiTokens.INFO, UiTokens.INFO_DIM, UiTokens.INFO);
        gHdr.addView(blockRateBadge);
        graphCard.addView(gHdr, UiTokens.matchWrap(0));

        graphStatsTv = UiTokens.monoLabel(ctx, "0 blocked • 0 allowed", 10.5f, UiTokens.TEXT_SECONDARY, false);
        graphCard.addView(graphStatsTv, UiTokens.matchWrap(UiTokens.dp(ctx, 2)));

        graphView = new TrafficGraphView(ctx);
        graphCard.addView(graphView, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        LinearLayout legendRow = new LinearLayout(ctx);
        legendRow.setOrientation(LinearLayout.HORIZONTAL);
        legendRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView lBlk = UiTokens.badge(ctx, "Blocked Ads", UiTokens.DANGER, UiTokens.DANGER_DIM);
        TextView lAlw = UiTokens.badge(ctx, "Allowed CDN/API", UiTokens.INFO, UiTokens.INFO_DIM);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lLp.rightMargin = UiTokens.dp(ctx, 6);
        legendRow.addView(lBlk, lLp);
        legendRow.addView(lAlw);
        graphCard.addView(legendRow, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));

        container.addView(graphCard, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        searchInput = new EditText(ctx);
        searchInput.setHint("Filter by domain or package...");
        searchInput.setHintTextColor(UiTokens.TEXT_MUTED);
        searchInput.setTextColor(UiTokens.TEXT_PRIMARY);
        searchInput.setTextSize(12f);
        searchInput.setSingleLine(true);
        searchInput.setBackground(UiTokens.rounded(ctx, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE, 10));
        int sp = UiTokens.dp(ctx, 10);
        searchInput.setPadding(sp, UiTokens.dp(ctx, 8), sp, UiTokens.dp(ctx, 8));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                refresh();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        container.addView(searchInput, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"All", "Blocked", "Allowed"};
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            TextView c = UiTokens.pillButton(ctx, names[i], UiTokens.TEXT_SECONDARY, UiTokens.BG_CARD, UiTokens.BORDER_SUBTLE);
            c.setTextSize(11f);
            c.setPadding(UiTokens.dp(ctx, 10), UiTokens.dp(ctx, 5), UiTokens.dp(ctx, 10), UiTokens.dp(ctx, 5));
            c.setOnClickListener(v -> {
                filterMode = mode;
                updateChips();
                refresh();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.rightMargin = UiTokens.dp(ctx, 6);
            chipRow.addView(c, lp);
            chips[i] = c;
        }
        container.addView(chipRow, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        feedBox = new LinearLayout(ctx);
        feedBox.setOrientation(LinearLayout.VERTICAL);
        container.addView(feedBox, UiTokens.matchWrap(UiTokens.dp(ctx, 8)));

        updateChips();
        refresh();
    }

    private void updateChips() {
        Context ctx = getContext();
        for (int i = 0; i < 3; i++) {
            boolean active = (i == filterMode);
            chips[i].setTextColor(active ? UiTokens.ACCENT : UiTokens.TEXT_SECONDARY);
            chips[i].setBackground(UiTokens.rounded(
                ctx, active ? UiTokens.ACCENT_DIM : UiTokens.BG_CARD,
                active ? UiTokens.ACCENT : UiTokens.BORDER_SUBTLE, 10
            ));
        }
    }

    public void refresh() {
        Context ctx = getContext();
        int blk = MuteAdsVpnService.blockedCount.get();
        int alw = MuteAdsVpnService.allowedCount.get();
        int total = blk + alw;
        int pct = total > 0 ? Math.round((blk * 100f) / total) : 0;
        blockRateBadge.setText(pct + "% blocked");
        graphStatsTv.setText(blk + " blocked • " + alw + " allowed");
        graphView.setPoints(TrackerStore.getTimelineSnapshot());

        feedBox.removeAllViews();

        List<TrackerStore.ActivityEvent> list = TrackerStore.getRecentEvents();
        int shown = 0;
        for (TrackerStore.ActivityEvent e : list) {
            if (filterMode == FILTER_BLOCKED && !e.blocked) continue;
            if (filterMode == FILTER_ALLOWED && e.blocked) continue;
            if (!query.isEmpty() && !e.host.toLowerCase(Locale.ROOT).contains(query)
                && !e.packageName.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            feedBox.addView(makeEventRow(ctx, e), UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
            shown++;
            if (shown >= 80) break;
        }

        if (shown == 0) {
            TextView empty = UiTokens.body(
                ctx,
                "No matching traffic captured yet. Start protection on an app and browse or stream to inspect live connections.",
                11.5f, UiTokens.TEXT_MUTED
            );
            feedBox.addView(empty, UiTokens.matchWrap(UiTokens.dp(ctx, 6)));
        }
    }

    private View makeEventRow(Context ctx, TrackerStore.ActivityEvent e) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(UiTokens.card(ctx));
        int p = UiTokens.dp(ctx, 9);
        row.setPadding(p, p, p, p);
        row.setClickable(true);
        row.setOnClickListener(v -> showEventActions(ctx, e));

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView hostTv = UiTokens.singleLine(ctx, e.host, 12.5f, UiTokens.TEXT_PRIMARY, true);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hLp.rightMargin = UiTokens.dp(ctx, 6);
        top.addView(hostTv, hLp);

        TextView pill = UiTokens.badge(
            ctx,
            e.blocked ? "BLOCKED" : "ALLOWED",
            e.blocked ? UiTokens.DANGER : UiTokens.INFO,
            e.blocked ? UiTokens.DANGER_DIM : UiTokens.INFO_DIM
        );
        top.addView(pill);
        row.addView(top, UiTokens.matchWrap(0));

        String meta = e.packageName + " • " + e.category + " • " + e.transport
            + " • " + timeFmt.format(new Date(e.timestampMs));
        row.addView(UiTokens.monoLabel(ctx, meta, 10f, UiTokens.TEXT_MUTED, false), UiTokens.matchWrap(UiTokens.dp(ctx, 3)));
        return row;
    }

    private void showEventActions(Context ctx, TrackerStore.ActivityEvent e) {
        String actionLabel = e.blocked ? "Allow this host" : "Block this host";
        new AlertDialog.Builder(ctx)
            .setTitle(e.host)
            .setMessage("App: " + e.packageName + "\nCategory: " + e.category + "\nVia: " + e.transport)
            .setPositiveButton(actionLabel, (d, w) -> {
                if (e.blocked) BlockRules.addAllowDomain(ctx, e.host);
                else BlockRules.addBlockDomain(ctx, e.host);
                MuteAdsVpnService.syncState(ctx);
                refresh();
            })
            .setNeutralButton("Open App", (d, w) -> {
                Intent i = new Intent(ctx, AppDetailActivity.class);
                i.putExtra(AppDetailActivity.EXTRA_PACKAGE, e.packageName);
                ctx.startActivity(i);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
