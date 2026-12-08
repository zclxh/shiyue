package com.shiyue.reader;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A hairline progress thread, not a ring. */
public final class ProgressLine extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float progress;
    private float shown;
    private int trackColor;
    private int fillColor;
    private final float thickness;

    public ProgressLine(Context context, int trackColor, int fillColor, float thicknessDp) {
        super(context);
        this.trackColor = trackColor;
        this.fillColor = fillColor;
        this.thickness = Theme.dp(context, thicknessDp);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setColors(int track, int fill) {
        this.trackColor = track;
        this.fillColor = fill;
        invalidate();
    }

    public void setProgress(float value, boolean animate) {
        progress = Math.max(0f, Math.min(1f, value));
        if (animate && !Motion.reduced()) {
            ValueAnimator animator = ValueAnimator.ofFloat(shown, progress);
            animator.setDuration(360);
            animator.setInterpolator(Motion.EASE_OUT);
            animator.addUpdateListener(a -> {
                shown = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            shown = progress;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = h / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(trackColor);
        rect.set(0, (h - thickness) / 2f, w, (h + thickness) / 2f);
        canvas.drawRoundRect(rect, radius, radius, paint);
        if (shown > 0) {
            paint.setColor(fillColor);
            rect.set(0, (h - thickness) / 2f, Math.max(thickness, w * shown), (h + thickness) / 2f);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }
}
