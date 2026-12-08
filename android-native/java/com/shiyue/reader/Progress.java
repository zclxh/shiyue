package com.shiyue.reader;

import org.json.JSONObject;

/** Per-book reading position. */
public final class Progress {
    public int chapterIndex;
    public float chapterProgress;
    public String chapterTitle = "";
    public long updatedAt;
    public boolean finished;

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("chapterIndex", chapterIndex);
            json.put("chapterProgress", chapterProgress);
            json.put("chapterTitle", chapterTitle);
            json.put("updatedAt", updatedAt);
            json.put("finished", finished);
        } catch (Exception ignored) {
        }
        return json;
    }

    public static Progress fromJson(JSONObject json) {
        if (json == null) return null;
        Progress progress = new Progress();
        progress.chapterIndex = json.optInt("chapterIndex", 0);
        progress.chapterProgress = (float) json.optDouble("chapterProgress", 0);
        progress.chapterTitle = json.optString("chapterTitle", "");
        progress.updatedAt = json.optLong("updatedAt", 0);
        progress.finished = json.optBoolean("finished", false);
        return progress;
    }

    public float overall(Book book) {
        if (book == null || !book.hasChapters()) return 0f;
        float value = (chapterIndex + Math.max(0f, Math.min(1f, chapterProgress))) / (float) book.chapters.size();
        return Math.max(0f, Math.min(1f, value));
    }

    public int percent(Book book) {
        return Math.round(overall(book) * 100f);
    }
}
