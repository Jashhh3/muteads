package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared dark-mode design tokens, rounded drawable factories, and anti-overlap helpers. */
public final class UiTokens {
    public static final int BG_PRIMARY = Color.parseColor("#0A0F0E");
    public static final int BG_CARD = Color.parseColor("#121A18");
    public static final int BG_CARD_ALT = Color.parseColor("#16211E");
    public static final int BG_PILL = Color.parseColor("#162320");
    public static final int BORDER_SUBTLE = Color.parseColor("#1F2F2B");
    public static final int BORDER_PILL = Color.parseColor("#2A403A");

    public static final int ACCENT = Color.parseColor("#10B981");
    public static final int ACCENT_DIM = Color.parseColor("#183E33");
    public static final int DANGER = Color.parseColor("#F87171");
    public static final int DANGER_DIM = Color.parseColor("#3B1C1E");
    public static final int WARNING = Color.parseColor("#FBBF24");
    public static final int WARNING_DIM = Color.parseColor("#3A2E14");
    public static final int INFO = Color.parseColor("#60A5FA");
    public static final int INFO_DIM = Color.parseColor("#1B2D44");

    public static final int TEXT_PRIMARY = Color.parseColor("#EDF7F3");
    public static final int TEXT_SECONDARY = Color.parseColor("#9EB3AC");
    public static final int TEXT_MUTED = Color.parseColor("#6F857E");

    private UiTokens() {}

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable rounded(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        if (strokeColor != 0) {
            gd.setStroke(Math.max(1, dp(ctx, 1)), strokeColor);
        }
        return gd;
    }

    public static GradientDrawable card(Context ctx) {
        return rounded(ctx, BG_CARD, BORDER_SUBTLE, 12);
    }

    public static TextView singleLine(Context ctx, String text, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text == null ? "" : text);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setMaxLines(1);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    public static TextView body(Context ctx, String text, float sp, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text == null ? "" : text);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setLineSpacing(0f, 1.2f);
        return tv;
    }

    public static TextView badge(Context ctx, String text, int fgColor, int bgColor) {
        TextView tv = singleLine(ctx, text, 9.5f, fgColor, true);
        tv.setBackground(rounded(ctx, bgColor, 0, 8));
        tv.setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2));
        return tv;
    }

    public static TextView pillButton(Context ctx, String text, int fgColor, int bgColor, int strokeColor) {
        TextView tv = singleLine(ctx, text, 12f, fgColor, true);
        tv.setBackground(rounded(ctx, bgColor, strokeColor, 10));
        tv.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public static LinearLayout.LayoutParams matchWrap(int topMarginPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = topMarginPx;
        return lp;
    }

    public static void applySafeScrollInsets(View scrollTarget, Context ctx, int extraBottomDp) {
        final int padH = dp(ctx, 14);
        scrollTarget.setPadding(padH, dp(ctx, 14), padH, dp(ctx, extraBottomDp));
        scrollTarget.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = 0;
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                top = sys.top;
                bottom = sys.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(padH, top + dp(ctx, 10), padH, bottom + dp(ctx, extraBottomDp));
            return insets;
        });
        scrollTarget.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { v.requestApplyInsets(); }
            @Override public void onViewDetachedFromWindow(View v) {}
        });
    }
}
