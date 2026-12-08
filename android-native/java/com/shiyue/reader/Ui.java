package com.shiyue.reader;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small set of native primitives. Every control is drawn from the same tokens. */
public final class Ui {
    public enum ButtonStyle { PRIMARY, SECONDARY, QUIET, ACCENT, DANGER }

    private Ui() {}

    public static int dp(Context context, float value) {
        return Math.round(Theme.dp(context, value));
    }

    public static float fdp(Context context, float value) {
        return Theme.dp(context, value);
    }

    public static TextView text(Context context, CharSequence value, float sp, int color, Typeface face) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(face);
        view.setIncludeFontPadding(false);
        view.setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY);
        view.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        return view;
    }

    public static TextView text(Context context, CharSequence value, float sp, int color, Typeface face, float lineHeight) {
        TextView view = text(context, value, sp, color, face);
        view.setLineSpacing(0f, lineHeight);
        return view;
    }

    public static TextView sans(Context context, CharSequence value, float sp, int color) {
        return text(context, value, sp, color, Theme.of(context).sans);
    }

    public static TextView sans(Context context, CharSequence value, float sp, int color, float lineHeight) {
        return text(context, value, sp, color, Theme.of(context).sans, lineHeight);
    }

    public static TextView sansMedium(Context context, CharSequence value, float sp, int color) {
        return text(context, value, sp, color, Theme.of(context).sansMedium);
    }

    public static TextView sansMedium(Context context, CharSequence value, float sp, int color, float lineHeight) {
        return text(context, value, sp, color, Theme.of(context).sansMedium, lineHeight);
    }

    public static TextView bold(Context context, CharSequence value, float sp, int color) {
        return text(context, value, sp, color, Theme.of(context).sansBold);
    }

    public static TextView black(Context context, CharSequence value, float sp, int color) {
        return text(context, value, sp, color, Theme.of(context).sansBlack);
    }

    public static TextView serif(Context context, CharSequence value, float sp, int color) {
        return text(context, value, sp, color, Theme.of(context).serif);
    }

    public static TextView serif(Context context, CharSequence value, float sp, int color, float lineHeight) {
        return text(context, value, sp, color, Theme.of(context).serif, lineHeight);
    }

    public static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    public static ScrollView scroll(Context context, Theme theme) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackgroundColor(theme.bg);
        return scroll;
    }

    public static HorizontalScrollView horizontalScroll(Context context) {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setClipToPadding(false);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return scroll;
    }

    public static View vspace(Context context, float dp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(context, dp)));
        return view;
    }

    public static View hspace(Context context, float dp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, dp), 1));
        return view;
    }

    public static View divider(Context context, Theme theme) {
        View view = new View(context);
        view.setBackgroundColor(theme.line);
        view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 0.5f))));
        return view;
    }

    public static View divider(Context context, int color) {
        View view = new View(context);
        view.setBackgroundColor(color);
        view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 0.5f))));
        return view;
    }

    public static void add(ViewGroup parent, View child, int width, int height) {
        parent.addView(child, new ViewGroup.LayoutParams(width, height));
    }

    public static void add(ViewGroup parent, View child, int width, int height, float left, float top, float right, float bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(parent.getContext(), left), dp(parent.getContext(), top),
                dp(parent.getContext(), right), dp(parent.getContext(), bottom));
        parent.addView(child, params);
    }

    public static void margins(View view, float left, float top, float right, float bottom) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        Context context = view.getContext();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) raw;
            params.setMargins(dp(context, left), dp(context, top), dp(context, right), dp(context, bottom));
            view.setLayoutParams(params);
        }
    }

    public static void weight(View view, float weight) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) params).weight = weight;
        }
    }

    public static GradientDrawable rounded(Context context, int fill, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(Theme.dp(context, radiusDp));
        return drawable;
    }

    public static GradientDrawable outlined(Context context, int fill, int stroke, float strokeDp, float radiusDp) {
        GradientDrawable drawable = rounded(context, fill, radiusDp);
        drawable.setStroke(Math.max(1, dp(context, strokeDp)), stroke);
        return drawable;
    }

    public static GradientDrawable circle(Context context, int fill) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(fill);
        return drawable;
    }

    public static Drawable ripple(Context context, Drawable content, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    public static void setCircleRipple(View view, Theme theme) {
        GradientDrawable mask = circle(view.getContext(), Color.WHITE);
        view.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Theme.alpha(theme.ink, 0.12f)), null, mask));
    }

    public static FrameLayout iconButton(Context context, Theme theme, Glyph.Type type, float iconSize, View.OnClickListener click) {
        FrameLayout button = new FrameLayout(context);
        button.setClickable(true);
        button.setFocusable(true);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)));
        setCircleRipple(button, theme);
        Glyph.IconView icon = new Glyph.IconView(context, type, iconSize, theme.ink, 1.9f, false);
        FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(dp(context, iconSize), dp(context, iconSize), Gravity.CENTER);
        button.addView(icon, iconParams);
        button.setContentDescription("");
        button.setOnClickListener(click);
        installPress(button, true);
        addFocusRing(button, context, theme, 24);
        return button;
    }

    public static FrameLayout iconButton(Context context, Theme theme, Glyph.Type type, float iconSize, String description, View.OnClickListener click) {
        FrameLayout button = iconButton(context, theme, type, iconSize, click);
        button.setContentDescription(description);
        return button;
    }

    public static TextView button(Context context, Theme theme, String label, ButtonStyle style, View.OnClickListener click) {
        TextView button = new TextView(context);
        button.setText(label);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        button.setTypeface(theme.sansBold);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setMinHeight(dp(context, 52));
        button.setPadding(dp(context, 22), 0, dp(context, 22), 0);
        button.setClickable(true);
        button.setFocusable(true);
        int fill, textColor, rippleColor, stroke = 0;
        float radius = 26;
        switch (style) {
            case SECONDARY:
                fill = Color.TRANSPARENT;
                textColor = theme.ink;
                rippleColor = Theme.alpha(theme.ink, 0.08f);
                stroke = theme.lineStrong;
                break;
            case QUIET:
                fill = Color.TRANSPARENT;
                textColor = theme.ink2;
                rippleColor = Theme.alpha(theme.ink, 0.07f);
                button.setPadding(dp(context, 12), 0, dp(context, 12), 0);
                break;
            case ACCENT:
                fill = theme.accent;
                textColor = theme.onAccent;
                rippleColor = Theme.alpha(theme.onAccent, 0.12f);
                break;
            case DANGER:
                fill = theme.dangerBg;
                textColor = theme.danger;
                rippleColor = Theme.alpha(theme.danger, 0.1f);
                break;
            default:
                fill = theme.ink;
                textColor = theme.bg;
                rippleColor = Theme.alpha(theme.bg, 0.14f);
                break;
        }
        Drawable background = stroke == 0
                ? rounded(context, fill, radius)
                : outlined(context, fill, stroke, 1.2f, radius);
        button.setBackground(ripple(context, background, rippleColor));
        button.setTextColor(textColor);
        button.setOnClickListener(click);
        installPress(button, true);
        addFocusRing(button, context, theme, radius);
        return button;
    }

    public static TextView chip(Context context, Theme theme, String label, boolean selected) {
        TextView chip = new TextView(context);
        chip.setText(label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        chip.setTypeface(selected ? theme.sansBold : theme.sansMedium);
        chip.setGravity(Gravity.CENTER);
        chip.setSingleLine(true);
        chip.setMinHeight(dp(context, 44));
        chip.setPadding(dp(context, 15), 0, dp(context, 15), 0);
        int fill = selected ? theme.ink : Color.TRANSPARENT;
        int color = selected ? theme.bg : theme.ink2;
        chip.setTextColor(color);
        chip.setBackground(ripple(context, outlined(context, fill, selected ? theme.ink : theme.lineStrong, 1.1f, 20), Theme.alpha(theme.ink, 0.08f)));
        chip.setClickable(true);
        chip.setFocusable(true);
        installPress(chip, false);
        addFocusRing(chip, context, theme, 20);
        return chip;
    }

    public static void addFocusRing(View view, Context context, Theme theme, float radiusDp) {
        StateListDrawable foreground = new StateListDrawable();
        foreground.addState(new int[]{android.R.attr.state_focused},
                outlined(context, Color.TRANSPARENT, theme.accentInk, 2f, radiusDp));
        foreground.addState(new int[]{}, rounded(context, Color.TRANSPARENT, radiusDp));
        view.setForeground(foreground);
    }

    public static void installPress(View view, boolean haptic) {
        final float pressed = 0.97f;
        view.setOnTouchListener((v, event) -> {
            if (!v.isEnabled()) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    v.animate().scaleX(pressed).scaleY(pressed).setDuration(100)
                            .setInterpolator(Motion.easeOut()).start();
                    break;
                case MotionEvent.ACTION_UP:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                            .setInterpolator(Motion.easeOut()).start();
                    if (haptic) {
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                            .setInterpolator(Motion.easeOut()).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    public static void setTextAlpha(TextView view, int color, float alpha) {
        view.setTextColor(Theme.alpha(color, alpha));
    }

    public static int color(Context context, int colorRes) {
        return context.getResources().getColor(colorRes, context.getTheme());
    }

    public static String formatMinutes(int minutes) {
        if (minutes <= 0) return "0 分钟";
        if (minutes < 60) return minutes + " 分钟";
        int hours = minutes / 60;
        int rest = minutes % 60;
        if (rest == 0) return hours + " 小时";
        return hours + " 小时 " + rest + " 分";
    }

    public static String relativeTime(long timestamp) {
        if (timestamp <= 0) return "";
        long diff = System.currentTimeMillis() - timestamp;
        if (diff < 60_000L) return "刚刚";
        if (diff < 3_600_000L) return Math.max(1, diff / 60_000L) + " 分钟前";
        if (diff < 86_400_000L) return Math.max(1, diff / 3_600_000L) + " 小时前";
        long days = diff / 86_400_000L;
        if (days == 1) return "昨天";
        if (days < 7) return days + " 天前";
        return new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date(timestamp));
    }

    public static String weekday() {
        String[] names = {"日", "一", "二", "三", "四", "五", "六"};
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        return "周" + names[calendar.get(java.util.Calendar.DAY_OF_WEEK) - 1];
    }

    public static String dateLabel() {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        return (calendar.get(java.util.Calendar.MONTH) + 1) + "月" + calendar.get(java.util.Calendar.DAY_OF_MONTH) + "日";
    }

    public static String greeting() {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (hour < 5) return "夜深了";
        if (hour < 11) return "早上好";
        if (hour < 14) return "中午好";
        if (hour < 18) return "下午好";
        return "晚上好";
    }

    public static String dayKey(long timestamp) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
        return format.format(new Date(timestamp));
    }

    public static TextView label(Context context, Theme theme, String value) {
        TextView text = text(context, value, Theme.CAPTION, theme.ink2, theme.sansMedium);
        text.setLetterSpacing(0.01f);
        return text;
    }

    public static void setAccessibilityHeading(View view, boolean heading) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    if (heading) info.setHeading(true);
                }
            });
        }
    }

    public static int measureText(TextView view, int width) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return view.getMeasuredHeight();
    }
}
