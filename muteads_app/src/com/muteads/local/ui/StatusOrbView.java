package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Glowing status orb reflecting MuteAds live protection state (Active, Bank/Gov Paused, Stopped). */
public final class StatusOrbView extends View {
    public static final int STATE_STOPPED = 0;
    public static final int STATE_ACTIVE = 1;
    public static final int STATE_PAUSED = 2;

    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int state = STATE_STOPPED;

    public StatusOrbView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(Math.max(1f, density));
        shadowPaint.setColor(0xFF0E1B33);
    }

    public void setState(int newState) {
        if (this.state != newState) {
            this.state = newState;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int s = Math.round(34f * density);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float outerR = Math.min(w, h) * 0.48f;
        float orbR = Math.min(w, h) * 0.28f;

        if (state == STATE_ACTIVE) {
            haloPaint.setShader(new RadialGradient(
                cx, cy, outerR,
                new int[]{0x55F4EFE6, 0x227CC4FF, 0x00000000},
                new float[]{0f, 0.6f, 1f},
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, outerR, haloPaint);
            discPaint.setColor(UiTokens.ACCENT);
            canvas.drawCircle(cx, cy, orbR, discPaint);
            ringPaint.setColor(0x55F4EFE6);
            canvas.drawCircle(cx, cy, orbR + 2f * density, ringPaint);
        } else if (state == STATE_PAUSED) {
            haloPaint.setShader(new RadialGradient(
                cx, cy, outerR,
                new int[]{0x44F6C177, 0x00000000},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, outerR, haloPaint);
            discPaint.setColor(UiTokens.WARNING);
            canvas.save();
            Path clip = new Path();
            clip.addCircle(cx, cy, orbR, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawCircle(cx, cy, orbR, discPaint);
            canvas.drawCircle(cx + orbR * 0.58f, cy - orbR * 0.12f, orbR * 0.92f, shadowPaint);
            canvas.restore();
        } else {
            discPaint.setColor(0xFF4B628A);
            canvas.save();
            Path clip = new Path();
            clip.addCircle(cx, cy, orbR, Path.Direction.CW);
            canvas.clipPath(clip);
            canvas.drawCircle(cx, cy, orbR, discPaint);
            canvas.drawCircle(cx + orbR * 0.45f, cy - orbR * 0.1f, orbR * 0.95f, shadowPaint);
            canvas.restore();
            ringPaint.setColor(UiTokens.BORDER_SUBTLE);
            canvas.drawCircle(cx, cy, orbR + 1.5f * density, ringPaint);
        }
    }
}
