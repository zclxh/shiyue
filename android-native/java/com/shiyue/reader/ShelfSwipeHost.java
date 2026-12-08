package com.shiyue.reader;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Intercepts horizontal gestures, leaving taps to the card and vertical drags to the page. */
final class ShelfSwipeHost extends FrameLayout {
    interface Listener { void onSwipe(int direction); }

    private final Listener listener;
    private final int slop;
    private final float threshold;
    private boolean enabled;
    private boolean horizontal;
    private boolean rejected;
    private float startX;
    private float startY;

    ShelfSwipeHost(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        threshold = Math.max(slop * 2, Ui.dp(context, 48));
    }

    void setSwipeEnabled(boolean enabled) { this.enabled = enabled; }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (!enabled) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                horizontal = false;
                rejected = false;
                getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                rejected = true;
                getParent().requestDisallowInterceptTouchEvent(false);
                break;
            case MotionEvent.ACTION_MOVE:
                if (rejected) break;
                float dx = Math.abs(event.getX() - startX);
                float dy = Math.abs(event.getY() - startY);
                if (Math.max(dx, dy) > slop) {
                    if (dx > dy * 1.2f) {
                        horizontal = true;
                        return true; // Android cancels the child's press/click.
                    }
                    rejected = true;
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                getParent().requestDisallowInterceptTouchEvent(false);
                break;
        }
        return horizontal;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!horizontal) return super.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) rejected = true;
        if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            float dx = event.getX() - startX;
            boolean switchBook = event.getActionMasked() == MotionEvent.ACTION_UP
                    && !rejected && Math.abs(dx) >= threshold;
            horizontal = false;
            getParent().requestDisallowInterceptTouchEvent(false);
            if (switchBook) listener.onSwipe(dx < 0 ? 1 : -1);
        }
        return true;
    }
}
