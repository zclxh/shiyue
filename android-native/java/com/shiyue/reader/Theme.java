package com.shiyue.reader;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;

/** Single source of truth for native colours, type and density. */
public final class Theme {
    public final boolean dark;
    public final int bg;
    public final int surface;
    public final int surfaceAlt;
    public final int ink;
    public final int ink2;
    public final int ink3;
    public final int line;
    public final int lineStrong;
    public final int accent;
    public final int accentPressed;
    public final int onAccent;
    public final int accentInk;
    public final int danger;
    public final int dangerBg;
    public final int success;
    public final int navBg;
    public final int deep;
    public final int onDeep;
    public final int scrim;

    public final Typeface sans;
    public final Typeface sansMedium;
    public final Typeface sansBold;
    public final Typeface sansBlack;
    public final Typeface serif;
    public final Typeface serifBold;

    // Type scale, in sp.
    public static final float DISPLAY = 40f;
    public static final float DISPLAY_SMALL = 34f;
    public static final float H1 = 30f;
    public static final float H2 = 24f;
    public static final float H3 = 19f;
    public static final float BODY = 16f;
    public static final float BODY_SMALL = 14f;
    public static final float LABEL = 13f;
    public static final float CAPTION = 11f;

    private Theme(boolean dark, Context context) {
        this.dark = dark;
        if (dark) {
            bg = 0xFF11120D;
            surface = 0xFF1A1C14;
            surfaceAlt = 0xFF24271C;
            ink = 0xFFF2F3E8;
            ink2 = 0xFFB4B7A6;
            ink3 = 0xFF8D9081;
            line = 0xFF303227;
            lineStrong = 0xFF464A38;
            accent = 0xFFD8F455;
            accentPressed = 0xFFC4DF43;
            onAccent = 0xFF15170A;
            accentInk = 0xFFD8F455;
            danger = 0xFFFF8B73;
            dangerBg = 0xFF3B211A;
            success = 0xFF9ED7A2;
            navBg = 0xFF171810;
            deep = 0xFF1B1D15;
            onDeep = 0xFFF2F3E8;
            scrim = 0xB3000000;
        } else {
            bg = 0xFFF1F2EA;
            surface = 0xFFFBFBF5;
            surfaceAlt = 0xFFE7E8DD;
            ink = 0xFF15160F;
            ink2 = 0xFF56594C;
            ink3 = 0xFF6D7062;
            line = 0xFFD2D4C7;
            lineStrong = 0xFFB5B8A8;
            accent = 0xFFD8F455;
            accentPressed = 0xFFC5E143;
            onAccent = 0xFF15170A;
            accentInk = 0xFF4D5A00;
            danger = 0xFFB4361F;
            dangerBg = 0xFFFFE7DE;
            success = 0xFF2E6B3A;
            navBg = 0xFFF7F8F0;
            deep = 0xFF15160F;
            onDeep = 0xFFF4F4EA;
            scrim = 0x8015160F;
        }

        sans = Typeface.create("sans-serif", Typeface.NORMAL);
        sansMedium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        sansBold = Typeface.create("sans-serif", Typeface.BOLD);
        Typeface black;
        try {
            black = Typeface.create("sans-serif-black", Typeface.NORMAL);
        } catch (Exception error) {
            black = sansBold;
        }
        sansBlack = black;
        serif = readingSerif(context);
        serifBold = Typeface.create(serif, Typeface.BOLD);
    }

    private static Typeface readingSerif;

    private static synchronized Typeface readingSerif(Context context) {
        if (readingSerif != null) return readingSerif;
        try {
            readingSerif = Typeface.createFromAsset(context.getAssets(), "fonts/NotoSerifSC-Regular.ttf");
        } catch (Exception error) {
            readingSerif = Typeface.create("serif", Typeface.NORMAL);
        }
        return readingSerif;
    }

    public static Theme of(Context context) {
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return new Theme(mode == Configuration.UI_MODE_NIGHT_YES, context);
    }

    public static float dp(Context context, float value) {
        return value * context.getResources().getDisplayMetrics().density;
    }

    public static int dpi(Context context, float value) {
        return Math.round(dp(context, value));
    }

    public static float screenWidthDp(Context context) {
        return context.getResources().getConfiguration().screenWidthDp;
    }

    public static boolean isExpanded(Context context) {
        // 10" Android tablets commonly report 800dp in portrait; keep the rail
        // for them instead of falling back to a phone bottom bar.
        return context.getResources().getConfiguration().screenWidthDp >= 720;
    }

    public static boolean isMedium(Context context) {
        return context.getResources().getConfiguration().screenWidthDp >= 600;
    }

    /** Wide enough for a true two-pane reading layout, not just a rail. */
    public static boolean isWide(Context context) {
        return context.getResources().getConfiguration().screenWidthDp >= 1000;
    }

    public static int alpha(int color, float alpha) {
        int a = Math.round(255 * Math.max(0f, Math.min(1f, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static int blend(int from, int to, float amount) {
        float a = Math.max(0f, Math.min(1f, amount));
        int ar = (from >> 16) & 0xFF, ag = (from >> 8) & 0xFF, ab = from & 0xFF;
        int br = (to >> 16) & 0xFF, bg = (to >> 8) & 0xFF, bb = to & 0xFF;
        int r = Math.round(ar + (br - ar) * a);
        int g = Math.round(ag + (bg - ag) * a);
        int b = Math.round(ab + (bb - ab) * a);
        return Color.rgb(r, g, b);
    }

    public int secondaryOn(int background) {
        return blend(ink, background, 0.34f);
    }
}
