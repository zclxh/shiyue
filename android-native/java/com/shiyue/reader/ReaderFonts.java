package com.shiyue.reader;

import android.graphics.Typeface;
import java.util.HashMap;
import java.util.Map;

final class ReaderFonts {
    static final String[] KEYS = {"serif", "system", "sans", "kai", "xiaowei"};
    static final String[] NAMES = {"思源宋体", "跟随系统", "系统黑体", "马善政楷体", "站酷小薇体"};
    private static final Map<String, Typeface> CACHE = new HashMap<>();

    static Typeface get(MainActivity app, String key) {
        if ("system".equals(key)) return Typeface.DEFAULT;
        if ("sans".equals(key)) return Typeface.create("sans-serif", Typeface.NORMAL);
        if (!"kai".equals(key) && !"xiaowei".equals(key)) return app.theme.serif;
        Typeface face = CACHE.get(key);
        if (face == null) {
            try {
                face = Typeface.createFromAsset(app.getAssets(), "fonts/" +
                        ("kai".equals(key) ? "MaShanZheng-Regular.ttf" : "ZCOOLXiaoWei-Regular.ttf"));
            } catch (RuntimeException ignored) { face = Typeface.DEFAULT; }
            CACHE.put(key, face);
        }
        return face;
    }
}
