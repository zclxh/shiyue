package com.shiyue.reader;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Material bottom sheet with a scrim, slide-up motion and a drag handle. */
public final class Sheet extends FrameLayout {
    private final Theme theme;
    private final FrameLayout host;
    private final FrameLayout panel;
    private final View scrim;
    private int bottomInset;
    private Runnable onDismiss;
    private boolean dismissing;
    private MaxHeightScrollView contentScroll;

    public Sheet(MainActivity app, Theme theme) {
        super(app);
        this.theme = theme;
        this.host = app.overlay;
        this.bottomInset = app.bottomInset;
        setClickable(true);
        scrim = new View(app);
        scrim.setBackgroundColor(theme.scrim);
        scrim.setOnClickListener(v -> dismiss());
        addView(scrim, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        panel = new FrameLayout(app);
        panel.setBackground(topRounded(app, theme.surface, 26));
        panel.setElevation(Ui.dp(app, 16));
        int displayWidth = app.getResources().getDisplayMetrics().widthPixels;
        int desiredWidth = app.isExpanded
                ? Math.min(Ui.dp(app, 620), displayWidth - Ui.dp(app, 40))
                : FrameLayout.LayoutParams.MATCH_PARENT;
        LayoutParams panelParams = new LayoutParams(desiredWidth, LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        addView(panel, panelParams);
    }

    public Sheet setContent(View content) {
        panel.removeAllViews();
        View handle = new View(getContext());
        handle.setBackground(Ui.rounded(getContext(), theme.lineStrong, 2));
        FrameLayout.LayoutParams handleParams = new FrameLayout.LayoutParams(Ui.dp(getContext(), 36), Ui.dp(getContext(), 4));
        handleParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        handleParams.topMargin = Ui.dp(getContext(), 10);
        panel.addView(handle, handleParams);
        content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                content.getPaddingRight(), Math.max(bottomInset, Ui.dp(getContext(), 20)) + Ui.dp(getContext(), 10));
        contentScroll = new MaxHeightScrollView(getContext());
        contentScroll.setFillViewport(false);
        contentScroll.setClipToPadding(false);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        contentScroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        contentParams.topMargin = Ui.dp(getContext(), 26);
        panel.addView(contentScroll, contentParams);
        return this;
    }

    public Sheet onDismiss(Runnable runnable) {
        this.onDismiss = runnable;
        return this;
    }

    public void setBottomInset(int inset) {
        this.bottomInset = inset;
        if (contentScroll != null && contentScroll.getChildCount() > 0) {
            View content = contentScroll.getChildAt(0);
            content.setPadding(content.getPaddingLeft(), content.getPaddingTop(),
                    content.getPaddingRight(), Math.max(this.bottomInset, Ui.dp(getContext(), 20)) + Ui.dp(getContext(), 10));
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int available = MeasureSpec.getSize(heightMeasureSpec);
        if (contentScroll != null && available > 0) {
            int max = Math.max(Ui.dp(getContext(), 220), available - Ui.dp(getContext(), 88));
            contentScroll.setMaxHeight(max);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    public void show() {
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        host.addView(this, params);
        setAlpha(1f);
        panel.post(() -> {
            float distance = panel.getHeight() + Ui.dp(getContext(), 40);
            panel.setTranslationY(distance);
            scrim.setAlpha(0f);
            panel.animate().translationY(0f).setDuration(320).setInterpolator(Motion.DRAWER).start();
            scrim.animate().alpha(1f).setDuration(200).setInterpolator(Motion.EASE_OUT).start();
        });
        announceForAccessibility("面板已打开");
    }

    public boolean isShowing() {
        return getParent() != null && !dismissing;
    }

    public void dismiss() {
        if (dismissing || getParent() == null) return;
        dismissing = true;
        MainActivity.hideKeyboard(this);
        scrim.animate().alpha(0f).setDuration(180).setInterpolator(Motion.EASE_OUT).start();
        panel.animate().translationY(panel.getHeight() + Ui.dp(getContext(), 40))
                .setDuration(240).setInterpolator(Motion.EASE_IN_OUT)
                .withEndAction(() -> {
                    host.removeView(this);
                    dismissing = false;
                    if (onDismiss != null) onDismiss.run();
                }).start();
        if (host.getContext() instanceof MainActivity) {
            ((MainActivity) host.getContext()).activeSheet = null;
        }
    }

    public static GradientDrawable topRounded(Context context, int fill, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        float r = Theme.dp(context, radiusDp);
        drawable.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return drawable;
    }

    public static LinearLayout body(Context context) {
        LinearLayout layout = Ui.column(context);
        layout.setPadding(Ui.dp(context, 22), 0, Ui.dp(context, 22), 0);
        return layout;
    }

    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeight = Integer.MAX_VALUE;

        MaxHeightScrollView(Context context) {
            super(context);
        }

        void setMaxHeight(int maxHeight) {
            if (this.maxHeight == maxHeight) return;
            this.maxHeight = maxHeight;
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            if (mode == MeasureSpec.UNSPECIFIED) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
            } else {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(
                        Math.min(size, maxHeight), mode);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    public static void addActions(Context context, LinearLayout parent, View... views) {
        LinearLayout row = Ui.row(context);
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            if (view == null) continue;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) params.leftMargin = Ui.dp(context, 10);
            row.addView(view, params);
        }
        parent.addView(row, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    public static View handleSpace(Context context, float dp) {
        View view = new View(context);
        view.setBackgroundColor(Color.TRANSPARENT);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(context, dp)));
        return view;
    }
}
