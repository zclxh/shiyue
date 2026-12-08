package com.shiyue.reader;

import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/** Purposeful motion only: state changes, entrances, sheets. Under 300ms unless it is a sheet. */
public final class Motion {
    public static final TimeInterpolator EASE_OUT = new PathInterpolator(0.23f, 1f, 0.32f, 1f);
    public static final TimeInterpolator EASE_IN_OUT = new PathInterpolator(0.77f, 0f, 0.175f, 1f);
    public static final TimeInterpolator DRAWER = new PathInterpolator(0.32f, 0.72f, 0f, 1f);

    private Motion() {}

    public static TimeInterpolator easeOut() {
        return EASE_OUT;
    }

    public static TimeInterpolator drawer() {
        return DRAWER;
    }

    public static boolean reduced() {
        try {
            return !ValueAnimator.areAnimatorsEnabled();
        } catch (Throwable error) {
            return false;
        }
    }

    public static long duration(long normal) {
        return reduced() ? 0L : normal;
    }

    public static void enterStagger(ViewGroup parent, float startDp) {
        if (reduced()) {
            for (int i = 0; i < parent.getChildCount(); i++) {
                parent.getChildAt(i).setAlpha(1f);
            }
            return;
        }
        float density = parent.getResources().getDisplayMetrics().density;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            child.setAlpha(0f);
            child.setTranslationY(startDp * density);
            child.animate().alpha(1f).translationY(0f)
                    .setDuration(220)
                    .setStartDelay(Math.min(i, 4) * 35L)
                    .setInterpolator(EASE_OUT)
                    .start();
        }
    }

    public static void fadeUp(View view) {
        if (reduced()) {
            view.setAlpha(1f);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(6f * density);
        view.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(EASE_OUT).start();
    }

    public static void screenIn(View view) {
        if (reduced()) {
            view.setAlpha(1f);
            view.setTranslationX(0f);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationX(18f * density);
        view.animate().alpha(1f).translationX(0f).setDuration(220).setInterpolator(EASE_OUT).start();
    }

    public static void screenOut(View view, Runnable end) {
        if (reduced()) {
            if (end != null) end.run();
            return;
        }
        view.animate().alpha(0f).translationX(-10f * view.getResources().getDisplayMetrics().density)
                .setDuration(150).setInterpolator(EASE_OUT)
                .withEndAction(end).start();
    }
}
