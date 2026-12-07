package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.muteads.local.R;

/** Translucent floating pill bottom navigation bar with 4 fixed tabs. */
public final class FloatingNavBar extends LinearLayout {
    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private static final String[] LABELS = {"Shield", "Apps", "Activity", "Rules"};
    private static final int[] ICONS = {
        R.drawable.ic_shield,
        R.drawable.ic_apps,
        R.drawable.ic_activity,
        R.drawable.ic_rules
    };

    private final LinearLayout[] items = new LinearLayout[4];
    private final ImageView[] iconViews = new ImageView[4];
    private final TextView[] labelViews = new TextView[4];
    private int selectedIndex = 0;
    private OnTabSelectedListener listener;

    public FloatingNavBar(Context ctx) {
        super(ctx);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int padH = UiTokens.dp(ctx, 6);
        int padV = UiTokens.dp(ctx, 4);
        setPadding(padH, padV, padH, padV);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiTokens.BG_PILL);
        bg.setCornerRadius(UiTokens.dp(ctx, 26));
        bg.setStroke(Math.max(1, UiTokens.dp(ctx, 1)), UiTokens.BORDER_PILL);
        setBackground(bg);
        setElevation(UiTokens.dp(ctx, 10));

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(ctx);
            item.setOrientation(VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setFocusable(true);
            item.setPadding(UiTokens.dp(ctx, 4), UiTokens.dp(ctx, 6), UiTokens.dp(ctx, 4), UiTokens.dp(ctx, 6));

            ImageView iv = new ImageView(ctx);
            iv.setImageResource(ICONS[i]);
            LayoutParams ivLp = new LayoutParams(UiTokens.dp(ctx, 18), UiTokens.dp(ctx, 18));
            item.addView(iv, ivLp);

            TextView tv = new TextView(ctx);
            tv.setText(LABELS[i]);
            tv.setTextSize(9.5f);
            tv.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
            tv.setMaxLines(1);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            LayoutParams tvLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            tvLp.topMargin = UiTokens.dp(ctx, 2);
            item.addView(tv, tvLp);

            item.setOnClickListener(v -> {
                setSelectedTab(idx);
                if (listener != null) listener.onTabSelected(idx);
            });

            LayoutParams itemLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            itemLp.leftMargin = UiTokens.dp(ctx, 2);
            itemLp.rightMargin = UiTokens.dp(ctx, 2);
            addView(item, itemLp);

            items[i] = item;
            iconViews[i] = iv;
            labelViews[i] = tv;
        }
        refreshSelection();
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.listener = listener;
    }

    public void setSelectedTab(int index) {
        if (index < 0 || index >= 4) return;
        selectedIndex = index;
        refreshSelection();
    }

    public int getSelectedTab() {
        return selectedIndex;
    }

    private void refreshSelection() {
        Context ctx = getContext();
        for (int i = 0; i < 4; i++) {
            boolean active = (i == selectedIndex);
            items[i].setBackground(active
                ? UiTokens.rounded(ctx, 0x2DF4EFE6, UiTokens.BORDER_PILL, 20)
                : null);
            int tint = active ? UiTokens.ACCENT : UiTokens.TEXT_MUTED;
            iconViews[i].setColorFilter(tint);
            labelViews[i].setTextColor(active ? UiTokens.ACCENT : UiTokens.TEXT_MUTED);
            labelViews[i].setTypeface(Typeface.create(Typeface.MONOSPACE, active ? Typeface.BOLD : Typeface.NORMAL));
        }
    }
}
