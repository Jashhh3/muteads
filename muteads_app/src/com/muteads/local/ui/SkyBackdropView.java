package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Fullscreen midnight sky gradient backdrop with soft ambient horizon glow (zero continuous animations). */
public final class SkyBackdropView extends View {
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean activeGlow = false;
    private int lastW = -1;
    private int lastH = -1;

    public SkyBackdropView(Context ctx) {
        super(ctx);
    }

    public void setActiveGlow(boolean active) {
        if (this.activeGlow != active) {
            this.activeGlow = active;
            lastW = -1;
            invalidate();
        }
    }

    private void ensureShaders(int w, int h) {
        if (w <= 0 || h <= 0 || (w == lastW && h == lastH)) return;
        lastW = w;
        lastH = h;

        basePaint.setShader(new LinearGradient(
            0f, 0f, 0f, h,
            new int[]{
                0xFF060B16,
                activeGlow ? 0xFF0E2346 : 0xFF0B162B,
                activeGlow ? 0xFF163D73 : 0xFF102447,
                0xFF070D19
            },
            new float[]{0f, 0.34f, 0.68f, 1f},
            Shader.TileMode.CLAMP
        ));

        float cx = w * 0.5f;
        float cy = h * 0.24f;
        float r = Math.max(w, h) * 0.62f;
        glowPaint.setShader(new RadialGradient(
            cx, cy, r,
            new int[]{
                activeGlow ? 0x3A7CC4FF : 0x2238629E,
                activeGlow ? 0x1A21528F : 0x0D163059,
                0x00070D19
            },
            new float[]{0f, 0.48f, 1f},
            Shader.TileMode.CLAMP
        ));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        ensureShaders(w, h);
        canvas.drawRect(0f, 0f, w, h, basePaint);
        canvas.drawRect(0f, 0f, w, h, glowPaint);
    }
}
