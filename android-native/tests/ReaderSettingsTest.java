package com.shiyue.reader;
import org.json.JSONObject;

public final class ReaderSettingsTest {
    public static void main(String[] args) throws Exception {
        for (String mode : new String[]{"horizontal", "vertical"}) {
            ReaderSettings settings = new ReaderSettings();
            settings.readingMode = mode;
            ReaderSettings restored = ReaderSettings.fromJson(settings.toJson());
            if (!mode.equals(restored.readingMode) || !mode.equals(settings.copy().readingMode)
                    || restored.horizontalPaging() != "horizontal".equals(mode)) throw new AssertionError(mode);
        }
        if (!ReaderSettings.fromJson(new JSONObject()).horizontalPaging()
                || !ReaderSettings.fromJson(new JSONObject().put("readingMode", "invalid")).horizontalPaging())
            throw new AssertionError("reading mode migration");
        for (String key : new String[]{"serif", "system", "sans", "kai", "xiaowei"}) {
            ReaderSettings settings = new ReaderSettings();
            settings.fontFamily = key;
            if (!key.equals(ReaderSettings.fromJson(settings.toJson()).fontFamily)
                    || !key.equals(settings.copy().fontFamily)) throw new AssertionError(key);
        }
        if (!"serif".equals(ReaderSettings.fromJson(new JSONObject()).fontFamily)) throw new AssertionError("migration");
        if (!"serif".equals(ReaderSettings.fromJson(new JSONObject().put("fontFamily", "missing")).fontFamily))
            throw new AssertionError("invalid font");
        System.out.println("PASS: font persistence, copying, old preferences migration, unknown font fallback");
    }
}
