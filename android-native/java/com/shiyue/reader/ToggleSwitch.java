package com.shiyue.reader;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A small platform-native switch, themed from the app palette. */
public final class ToggleSwitch extends View {
    private boolean checked;
    private float position;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int onColor;
    private int offColor;
    private int thumbColor;
    private final Runnable onChange;

    public ToggleSwitch(Context context, Theme theme, boolean checked, Runnable onChange) {
        super(context);
        this.checked = checked;
        this.onChange = onChange;
        this.onColor = theme.accent;
        this.offColor = theme.surfaceAlt;
        this.thumbColor = checked ? theme.onAccent : theme.ink2;
        position = checked ? 1f : 0f;
        setClickable(true);
        setFocusable(true);
        setContentDescription(checked ? "已启用" : "已停用");
        setOnClickListener(v -> setChecked(!this.checked, true));
        Ui.installPress(this, false);
        Ui.addFocusRing(this, context, theme, 16);
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value, boolean animate) {
        checked = value;
        setContentDescription(checked ? "已启用" : "已停用");
        float target = checked ? 1f : 0f;
        if (animate && !Motion.reduced()) {
            ValueAnimator animator = ValueAnimator.ofFloat(position, target);
            animator.setDuration(180);
            animator.setInterpolator(Motion.EASE_OUT);
            animator.addUpdateListener(a -> {
                position = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            position = target;
            invalidate();
        }
        if (onChange != null) onChange.run();
        announceForAccessibility(checked ? "已启用" : "已停用");
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Ui.dp(getContext(), 48), Ui.dp(getContext(), 30));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float trackH = Ui.fdp(getContext(), 26);
        float trackW = Ui.fdp(getContext(), 44);
        float left = (w - trackW) / 2f;
        float top = (h - trackH) / 2f;
        int track = Theme.blend(offColor, onColor, position);
        paint.setColor(track);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(new RectF(left, top, left + trackW, top + trackH), trackH / 2f, trackH / 2f, paint);
        float thumbRadius = trackH / 2f - Ui.fdp(getContext(), 3);
        float thumbX = left + trackH / 2f + position * (trackW - trackH);
        paint.setColor(checked ? Theme.blend(thumbColor, thumbColor, 1f) : thumbColor);
        canvas.drawCircle(thumbX, h / 2f, thumbRadius, paint);
        // A tiny inner dot keeps the on-state legible without a glow.
        if (position > 0.4f) {
            paint.setColor(0xFF15170A);
            paint.setAlpha(Math.round(255 * Math.min(1f, (position - 0.4f) / 0.6f)));
            canvas.drawCircle(thumbX, h / 2f, Ui.fdp(getContext(), 2), paint);
            paint.setAlpha(255);
        }
    }
}
