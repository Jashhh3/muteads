package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Subtle sine wave divider between MuteAds sections. */
public final class WavyRuleView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;

    public WavyRuleView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        paint.setColor(UiTokens.BORDER_SUBTLE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int h = Math.round(10f * density);
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec), h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        float midY = getHeight() * 0.5f;
        float amp = 1.8f * density;
        float period = 18f * density;

        path.reset();
        path.moveTo(0f, midY);
        for (float x = 0f; x <= w + period; x += 4f * density) {
            float y = midY + (float) Math.sin((x / period) * Math.PI * 2.0) * amp;
            path.lineTo(x, y);
        }
        canvas.drawPath(path, paint);
    }
}
