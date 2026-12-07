package com.muteads.local.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import com.muteads.local.data.TrackerStore;

/** Lightweight Canvas stacked-bar chart showing live Blocked vs Allowed traffic over 10s buckets. */
public final class TrafficGraphView extends View {
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint allowedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blockedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();

    private TrackerStore.TimelinePoint[] points = new TrackerStore.TimelinePoint[12];
    private final float density;

    public TrafficGraphView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;

        gridPaint.setColor(UiTokens.BORDER_SUBTLE);
        gridPaint.setStrokeWidth(Math.max(1f, density));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setPathEffect(new DashPathEffect(new float[]{4f * density, 4f * density}, 0f));

        labelPaint.setColor(UiTokens.TEXT_MUTED);
        labelPaint.setTextSize(9f * density);
        labelPaint.setTypeface(android.graphics.Typeface.MONOSPACE);

        allowedPaint.setColor(UiTokens.INFO);
        allowedPaint.setStyle(Paint.Style.FILL);

        blockedPaint.setColor(UiTokens.DANGER);
        blockedPaint.setStyle(Paint.Style.FILL);

        emptyTrackPaint.setColor(0x55162540);
        emptyTrackPaint.setStyle(Paint.Style.FILL);
    }

    public void setPoints(TrackerStore.TimelinePoint[] snapshot) {
        if (snapshot != null && snapshot.length > 0) {
            this.points = snapshot;
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int h = Math.round(108f * density);
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec), h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float padLeft = 24f * density;
        float padRight = 6f * density;
        float padTop = 8f * density;
        float padBottom = 18f * density;

        float chartW = Math.max(1f, w - padLeft - padRight);
        float chartH = Math.max(1f, h - padTop - padBottom);
        float baseY = padTop + chartH;

        int maxTotal = 1;
        int sumAll = 0;
        for (TrackerStore.TimelinePoint p : points) {
            if (p == null) continue;
            int t = p.blocked + p.allowed;
            sumAll += t;
            if (t > maxTotal) maxTotal = t;
        }
        // Round ceiling nicely to an even step >= 4
        int niceMax = Math.max(4, ((maxTotal + 3) / 4) * 4);

        // Horizontal reference lines (top, 50%, baseline)
        canvas.drawLine(padLeft, padTop, w - padRight, padTop, gridPaint);
        canvas.drawLine(padLeft, padTop + chartH * 0.5f, w - padRight, padTop + chartH * 0.5f, gridPaint);
        canvas.drawLine(padLeft, baseY, w - padRight, baseY, gridPaint);

        // Y-axis ticks
        canvas.drawText(String.valueOf(niceMax), 0f, padTop + 8f * density, labelPaint);
        canvas.drawText(String.valueOf(niceMax / 2), 0f, padTop + chartH * 0.5f + 3f * density, labelPaint);
        canvas.drawText("0", 0f, baseY, labelPaint);

        int n = points.length;
        float slotW = chartW / n;
        float barW = Math.min(18f * density, slotW * 0.56f);
        float radius = 3f * density;
        float gap = 1.5f * density;

        for (int i = 0; i < n; i++) {
            TrackerStore.TimelinePoint pt = points[i];
            int blk = pt != null ? pt.blocked : 0;
            int alw = pt != null ? pt.allowed : 0;
            int tot = blk + alw;

            float cx = padLeft + i * slotW + slotW * 0.5f;
            float left = cx - barW * 0.5f;
            float right = cx + barW * 0.5f;

            // Subtle slot pillar
            barRect.set(left, padTop, right, baseY);
            canvas.drawRoundRect(barRect, radius, radius, emptyTrackPaint);

            if (tot == 0) continue;

            float alwH = (alw / (float) niceMax) * chartH;
            float blkH = (blk / (float) niceMax) * chartH;
            float curBottom = baseY;

            if (alw > 0) {
                float drawAlw = Math.max(3f * density, alwH);
                float top = Math.max(padTop, curBottom - drawAlw);
                barRect.set(left, top, right, curBottom);
                canvas.drawRoundRect(barRect, radius, radius, allowedPaint);
                curBottom = top - gap;
            }
            if (blk > 0 && curBottom > padTop) {
                float drawBlk = Math.max(3f * density, blkH);
                float top = Math.max(padTop, curBottom - drawBlk);
                barRect.set(left, top, right, curBottom);
                canvas.drawRoundRect(barRect, radius, radius, blockedPaint);
            }
        }

        // X-axis time hints
        canvas.drawText("-2m", padLeft, h - 3f * density, labelPaint);
        float midX = padLeft + chartW * 0.47f;
        canvas.drawText("-1m", midX, h - 3f * density, labelPaint);
        String nowTxt = "Now";
        float nowW = labelPaint.measureText(nowTxt);
        canvas.drawText(nowTxt, w - padRight - nowW, h - 3f * density, labelPaint);

        if (sumAll == 0) {
            String hint = "Waiting for app traffic...";
            float hw = labelPaint.measureText(hint);
            canvas.drawText(hint, padLeft + (chartW - hw) * 0.5f, padTop + chartH * 0.5f - 4f * density, labelPaint);
        }
    }
}
