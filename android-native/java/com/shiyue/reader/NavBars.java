package com.shiyue.reader;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Material navigation destinations, rendered as native pressed views. */
public final class NavBars {
    public interface Listener {
        void onDestination(int id);
    }

    public static final int SHELF = 1;
    public static final int DISCOVER = 2;
    public static final int SEARCH = 3;

    private static final int[] IDS = {SHELF, DISCOVER, SEARCH};
    private static final String[] LABELS = {"书架", "发现", "搜索"};
    private static final Glyph.Type[] ICONS = {
            Glyph.Type.SHELF, Glyph.Type.DISCOVER, Glyph.Type.SEARCH
    };

    private NavBars() {}

    public static int indexFor(int id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i] == id) return i;
        return 0;
    }

    public static final class Bottom extends FrameLayout {
        private final Theme theme;
        private final Listener listener;
        private final View indicator;
        private final LinearLayout items;
        private final java.util.List<NavItem> navItems = new java.util.ArrayList<>();
        private int selected;
        private int bottomInset;
        private float targetX;
        private ValueAnimator animator;

        public Bottom(Context context, Theme theme, int selectedId, int bottomInset, Listener listener) {
            super(context);
            this.theme = theme;
            this.listener = listener;
            this.selected = indexFor(selectedId);
            this.bottomInset = bottomInset;
            setBackgroundColor(theme.navBg);
            setElevation(Ui.dp(context, 8));
            setPadding(0, 0, 0, bottomInset);
            View hairline = new View(context);
            hairline.setBackgroundColor(theme.line);
            addView(hairline, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 1), Gravity.TOP));

            indicator = new View(context);
            indicator.setBackground(Ui.rounded(context, theme.accent, 16));
            FrameLayout.LayoutParams ind = new FrameLayout.LayoutParams(Ui.dp(context, 54), Ui.dp(context, 32));
            ind.gravity = Gravity.TOP | Gravity.START;
            ind.topMargin = Ui.dp(context, 8);
            addView(indicator, ind);

            items = Ui.row(context);
            items.setGravity(Gravity.CENTER);
            addView(items, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 64), Gravity.TOP));
            for (int i = 0; i < IDS.length; i++) {
                NavItem item = new NavItem(context, theme, ICONS[i], LABELS[i], i, selected);
                item.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
                item.setOnClickListener(v -> {
                    select(item.index, true);
                    listener.onDestination(IDS[item.index]);
                });
                items.addView(item);
                navItems.add(item);
            }
            if (android.os.Build.VERSION.SDK_INT >= 28) setAccessibilityPaneTitle("主要导航");
        }

        public void setBottomInset(int inset) {
            this.bottomInset = inset;
            setPadding(0, 0, 0, inset);
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int height = Ui.dp(getContext(), 64) + bottomInset;
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            positionIndicator(false);
        }

        private void positionIndicator(boolean animate) {
            int width = items.getWidth();
            if (width <= 0) {
                items.post(() -> positionIndicator(false));
                return;
            }
            int itemWidth = width / IDS.length;
            float nextX = selected * itemWidth + (itemWidth - Ui.dp(getContext(), 54)) / 2f;
            if (animator != null) animator.cancel();
            if (animate && !Motion.reduced()) {
                animator = ValueAnimator.ofFloat(indicator.getTranslationX(), nextX);
                animator.setDuration(280);
                animator.setInterpolator(Motion.DRAWER);
                animator.addUpdateListener(a -> indicator.setTranslationX((float) a.getAnimatedValue()));
                animator.start();
            } else {
                indicator.setTranslationX(nextX);
            }
        }

        public void select(int index, boolean animate) {
            if (index < 0 || index >= navItems.size()) return;
            selected = index;
            for (int i = 0; i < navItems.size(); i++) navItems.get(i).setActive(i == selected);
            positionIndicator(animate);
        }
    }

    public static final class Rail extends FrameLayout {
        private final Theme theme;
        private final Listener listener;
        private final View indicator;
        private final java.util.List<NavItem> navItems = new java.util.ArrayList<>();
        private int selected;
        private int topInset;
        private ValueAnimator animator;

        public Rail(Context context, Theme theme, int selectedId, int topInset, int bottomInset, Listener listener) {
            super(context);
            this.theme = theme;
            this.listener = listener;
            this.selected = indexFor(selectedId);
            this.topInset = topInset;
            setBackgroundColor(theme.navBg);
            setPadding(0, topInset, 0, bottomInset);

            View border = new View(context);
            border.setBackgroundColor(theme.line);
            addView(border, new LayoutParams(Ui.dp(context, 1), LayoutParams.MATCH_PARENT, Gravity.END));

            BrandMarkView brand = new BrandMarkView(context, 30f);
            LayoutParams brandParams = new LayoutParams(Ui.dp(context, 30), Ui.dp(context, 30));
            brandParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            brandParams.topMargin = Ui.dp(context, 22);
            addView(brand, brandParams);

            indicator = new View(context);
            indicator.setBackground(Ui.rounded(context, theme.accent, 18));
            LayoutParams ind = new LayoutParams(Ui.dp(context, 60), Ui.dp(context, 56));
            ind.gravity = Gravity.TOP | Gravity.START;
            ind.leftMargin = Ui.dp(context, 14);
            addView(indicator, ind);

            LinearLayout column = Ui.column(context);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setPadding(0, Ui.dp(context, 82), 0, 0);
            addView(column, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP));
            for (int i = 0; i < IDS.length; i++) {
                NavItem item = new NavItem(context, theme, ICONS[i], LABELS[i], i, selected);
                item.setRail(true);
                item.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(context, 76), Ui.dp(context, 68)));
                item.setOnClickListener(v -> {
                    select(item.index, true);
                    listener.onDestination(IDS[item.index]);
                });
                column.addView(item);
                navItems.add(item);
            }
            if (android.os.Build.VERSION.SDK_INT >= 28) setAccessibilityPaneTitle("主要导航");
        }

        public void setInsets(int top, int bottom) {
            this.topInset = top;
            setPadding(0, top, 0, bottom);
            requestLayout();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(Ui.dp(getContext(), 88), MeasureSpec.EXACTLY), heightMeasureSpec);
            indicator.setTranslationY(Ui.dp(getContext(), 82) + selected * Ui.dp(getContext(), 68) + 6);
        }

        public void select(int index, boolean animate) {
            if (index < 0 || index >= navItems.size()) return;
            selected = index;
            float target = Ui.dp(getContext(), 82) + index * Ui.dp(getContext(), 68) + 6;
            if (animator != null) animator.cancel();
            if (animate && !Motion.reduced()) {
                animator = ValueAnimator.ofFloat(indicator.getTranslationY(), target);
                animator.setDuration(280);
                animator.setInterpolator(Motion.DRAWER);
                animator.addUpdateListener(a -> indicator.setTranslationY((float) a.getAnimatedValue()));
                animator.start();
            } else {
                indicator.setTranslationY(target);
            }
            for (int i = 0; i < navItems.size(); i++) navItems.get(i).setActive(i == selected);
        }
    }

    private static final class NavItem extends FrameLayout {
        final int index;
        private final Theme theme;
        private final Glyph.IconView icon;
        private final TextView label;
        private final boolean rail;
        private boolean active;

        NavItem(Context context, Theme theme, Glyph.Type type, String text, int index, int selected) {
            super(context);
            this.theme = theme;
            this.index = index;
            this.rail = false;
            setClickable(true);
            setFocusable(true);
            setContentDescription(text);
            setBackgroundColor(Color.TRANSPARENT);
            LinearLayout column = Ui.column(context);
            column.setGravity(Gravity.CENTER);
            icon = new Glyph.IconView(context, type, 23f, theme.ink2, 1.8f, false);
            label = Ui.sansMedium(context, text, 11f, theme.ink2);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Ui.dp(context, 24), Ui.dp(context, 24));
            column.addView(icon, iconParams);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = Ui.dp(context, 3);
            column.addView(label, labelParams);
            addView(column, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                    animate().scaleX(0.94f).scaleY(0.94f).setDuration(100).setInterpolator(Motion.EASE_OUT).start();
                } else if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                        || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                    animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(Motion.EASE_OUT).start();
                }
                return false;
            });
            setActive(index == selected);
        }

        void setRail(boolean rail) {
            // Rail layout is driven by the parent's fixed width; the same item works visually.
        }

        void setActive(boolean active) {
            this.active = active;
            setSelected(active);
            icon.setColor(active ? theme.ink : theme.ink2);
            label.setTextColor(active ? theme.ink : theme.ink2);
            label.setTypeface(active ? theme.sansBold : theme.sansMedium);
        }
    }
}
