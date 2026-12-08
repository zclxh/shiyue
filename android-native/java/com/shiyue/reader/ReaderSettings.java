package com.shiyue.reader;

import org.json.JSONObject;

/** Reader preferences are independent from the app light/dark theme. */
public final class ReaderSettings {
    public static final String THEME_PAPER = "paper";
    public static final String THEME_SEPIA = "sepia";
    public static final String THEME_MINT = "mint";
    public static final String THEME_NIGHT = "night";

    public String theme = THEME_PAPER;
    public int fontSizeSp = 19;
    public float lineHeight = 1.7f;
    public String fontFamily = "serif";
    public String readingMode = "horizontal";

    public boolean horizontalPaging() { return "horizontal".equals(readingMode); }
    /** 1 = single readable stream, 2 = two-column spreads on wide screens. */
    public int columns = 2;

    public ReaderSettings copy() {
        ReaderSettings copy = new ReaderSettings();
        copy.theme = theme;
        copy.fontSizeSp = fontSizeSp;
        copy.lineHeight = lineHeight;
        copy.fontFamily = fontFamily;
        copy.readingMode = readingMode;
        copy.columns = columns;
        return copy;
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("theme", theme);
            json.put("fontSizeSp", fontSizeSp);
            json.put("lineHeight", lineHeight);
            json.put("fontFamily", fontFamily);
            json.put("readingMode", readingMode);
            json.put("columns", columns);
        } catch (Exception ignored) {
        }
        return json;
    }

    public static ReaderSettings fromJson(JSONObject json) {
        ReaderSettings settings = new ReaderSettings();
        if (json == null) return settings;
        settings.theme = json.optString("theme", THEME_PAPER);
        settings.fontSizeSp = Math.max(15, Math.min(26, json.optInt("fontSizeSp", 19)));
        settings.lineHeight = (float) Math.max(1.45, Math.min(2.1, json.optDouble("lineHeight", 1.7)));
        settings.columns = json.optInt("columns", 2) == 2 ? 2 : 1;
        settings.readingMode = "vertical".equals(json.optString("readingMode")) ? "vertical" : "horizontal";
        String font = json.optString("fontFamily", "serif");
        if ("system".equals(font) || "sans".equals(font) || "kai".equals(font) || "xiaowei".equals(font))
            settings.fontFamily = font;
        return settings;
    }

    public boolean twoColumns() {
        return columns == 2;
    }

    public int background() {
        switch (theme) {
            case THEME_SEPIA: return 0xFFF3E8D6;
            case THEME_MINT: return 0xFFE7F0E4;
            case THEME_NIGHT: return 0xFF141512;
            default: return 0xFFFAF8F1;
        }
    }

    public int ink() {
        switch (theme) {
            case THEME_SEPIA: return 0xFF3A2E21;
            case THEME_MINT: return 0xFF1E2B23;
            case THEME_NIGHT: return 0xFFC8C4B9;
            default: return 0xFF20201B;
        }
    }

    public int secondaryInk() {
        switch (theme) {
            case THEME_SEPIA: return 0xFF6E5C48;
            case THEME_MINT: return 0xFF5B6B61;
            case THEME_NIGHT: return 0xFF8C897F;
            default: return 0xFF6A6B62;
        }
    }

    public int line() {
        switch (theme) {
            case THEME_SEPIA: return 0xFFDDD0BC;
            case THEME_MINT: return 0xFFCFDBCC;
            case THEME_NIGHT: return 0xFF32342D;
            default: return 0xFFE3E0D5;
        }
    }

    public boolean isDark() {
        return THEME_NIGHT.equals(theme);
    }

    public boolean isNight() {
        return isDark();
    }

    public String label() {
        switch (theme) {
            case THEME_SEPIA: return "米黄";
            case THEME_MINT: return "青墨";
            case THEME_NIGHT: return "夜黑";
            default: return "纸白";
        }
    }
}
