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

/** Midnight Sapphire & Frosted Glass UI tokens, editorial serif & monospace typography helpers. */
public final class UiTokens {
    // Deep sapphire & atmospheric surfaces
    public static final int BG_PRIMARY = Color.parseColor("#070D19");
    public static final int SKY_MID = Color.parseColor("#0D1E3A");
    public static final int SKY_GLOW = Color.parseColor("#184276");
    public static final int BG_CARD = Color.parseColor("#BF101B30");
    public static final int BG_CARD_ALT = Color.parseColor("#CC162540");
    public static final int BG_PILL = Color.parseColor("#EB0E1A2E");
    public static final int BORDER_SUBTLE = Color.parseColor("#2A4169");
    public static final int BORDER_PILL = Color.parseColor("#3D5B8C");

    // Primary ivory contrast + Sky Blue telemetry + Coral Rose block
    public static final int ACCENT = Color.parseColor("#F4EFE6");
    public static final int ACCENT_DIM = Color.parseColor("#283E66");
    public static final int IVORY_INK = Color.parseColor("#091326");
    public static final int DANGER = Color.parseColor("#F28B82");
    public static final int DANGER_DIM = Color.parseColor("#3D1E29");
    public static final int WARNING = Color.parseColor("#F6C177");
    public static final int WARNING_DIM = Color.parseColor("#3B2D1B");
    public static final int INFO = Color.parseColor("#7CC4FF");
    public static final int INFO_DIM = Color.parseColor("#193252");
    public static final int MINT_ACTIVE = Color.parseColor("#6EE7B7");
    public static final int MINT_DIM = Color.parseColor("#143B3A");

    public static final int TEXT_PRIMARY = Color.parseColor("#F4EFE6");
    public static final int TEXT_SECONDARY = Color.parseColor("#AFC1DF");
    public static final int TEXT_MUTED = Color.parseColor("#7388AC");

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

    public static GradientDrawable dashed(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        gd.setStroke(Math.max(1, dp(ctx, 1)), strokeColor, dp(ctx, 4), dp(ctx, 3));
        return gd;
    }

    public static GradientDrawable card(Context ctx) {
        return rounded(ctx, BG_CARD, BORDER_SUBTLE, 16);
    }

    public static TextView editorialTitle(Context ctx, String text, float sp, int color) {
        TextView tv = singleLine(ctx, text, sp, color, true);
        tv.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tv.setLetterSpacing(-0.01f);
        return tv;
    }

    public static TextView monoLabel(Context ctx, String text, float sp, int color, boolean bold) {
        TextView tv = singleLine(ctx, text, sp, color, bold);
        tv.setTypeface(Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL));
        return tv;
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
        tv.setLineSpacing(0f, 1.24f);
        return tv;
    }

    public static TextView badge(Context ctx, String text, int fgColor, int bgColor) {
        TextView tv = monoLabel(ctx, text, 9.5f, fgColor, true);
        tv.setBackground(rounded(ctx, bgColor, 0, 20));
        tv.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
        return tv;
    }

    public static TextView dottedBadge(Context ctx, String text, int fgColor, int bgColor, int strokeColor) {
        TextView tv = monoLabel(ctx, text, 9.5f, fgColor, true);
        tv.setBackground(dashed(ctx, bgColor, strokeColor, 20));
        tv.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
        return tv;
    }

    public static TextView pillButton(Context ctx, String text, int fgColor, int bgColor, int strokeColor) {
        TextView tv = singleLine(ctx, text, 12f, fgColor, true);
        tv.setBackground(rounded(ctx, bgColor, strokeColor, 22));
        tv.setPadding(dp(ctx, 13), dp(ctx, 8), dp(ctx, 13), dp(ctx, 8));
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
