package com.shiyue.reader;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Seven honest reading bars. Data, not a decorative sparkline. */
public final class WeekChart extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<AppState.DayStat> data = new ArrayList<>();
    private int inkColor;
    private int mutedColor;
    private int accentColor;
    private int trackColor;
    private float progress = 1f;

    public WeekChart(Context context, List<AppState.DayStat> data,
                     int inkColor, int mutedColor, int accentColor, int trackColor) {
        super(context);
        this.data = new ArrayList<>(data);
        this.inkColor = inkColor;
        this.mutedColor = mutedColor;
        this.accentColor = accentColor;
        this.trackColor = trackColor;
        setContentDescription("近七日阅读时长");
    }

    public void animateIn() {
        if (Motion.reduced()) {
            progress = 1f;
            invalidate();
            return;
        }
        progress = 0f;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(460);
        animator.setInterpolator(Motion.EASE_OUT);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    public void setData(List<AppState.DayStat> stats) {
        data = new ArrayList<>(stats);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Math.max(Ui.dp(getContext(), 142), MeasureSpec.getSize(heightMeasureSpec));
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (data.isEmpty()) return;
        float density = getResources().getDisplayMetrics().density;
        float top = 16f * density;
        float bottom = getHeight() - 26f * density;
        float labelY = getHeight() - 7f * density;
        float unit = (getWidth() - 6f * density) / data.size();
        long max = 1;
        boolean any = false;
        for (AppState.DayStat stat : data) {
            max = Math.max(max, stat.seconds);
            if (stat.seconds > 0) any = true;
        }
        paint.setStyle(Paint.Style.FILL);
        if (!any) {
            // An empty week should read as empty, not as seven vertical placeholders.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, 0.5f * density));
            paint.setColor(trackColor);
            canvas.drawLine(3f * density, bottom - 14f * density,
                    getWidth() - 3f * density, bottom - 14f * density, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                    android.graphics.Typeface.NORMAL));
            paint.setTextSize(10f * density);
            paint.setColor(mutedColor);
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < data.size(); i++) {
                AppState.DayStat stat = data.get(i);
                float cx = i * unit + unit / 2f + 3f * density;
                paint.setColor(stat.today ? inkColor : mutedColor);
                canvas.drawText(stat.label, cx, labelY, paint);
            }
            return;
        }
        for (int i = 0; i < data.size(); i++) {
            AppState.DayStat stat = data.get(i);
            float barWidth = Math.min(16f * density, unit * 0.42f);
            float cx = i * unit + unit / 2f + 3f * density;
            float barBottom = bottom - 14f * density;
            paint.setColor(trackColor);
            RectF track = new RectF(cx - barWidth / 2f, top, cx + barWidth / 2f, barBottom);
            canvas.drawRoundRect(track, barWidth / 2f, barWidth / 2f, paint);
            if (stat.seconds > 0) {
                float fraction = (float) stat.seconds / (float) max;
                float height = Math.max(10f * density, (barBottom - top) * fraction) * progress;
                paint.setColor(stat.today ? accentColor : inkColor);
                RectF bar = new RectF(cx - barWidth / 2f, barBottom - height,
                        cx + barWidth / 2f, barBottom);
                canvas.drawRoundRect(bar, barWidth / 2f, barWidth / 2f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                    android.graphics.Typeface.NORMAL));
            paint.setTextSize(10f * density);
            paint.setColor(stat.today ? inkColor : mutedColor);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(stat.label, cx, labelY, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, 0.5f * density));
        paint.setColor(trackColor);
        canvas.drawLine(3f * density, bottom - 14f * density,
                getWidth() - 3f * density, bottom - 14f * density, paint);
    }
}
