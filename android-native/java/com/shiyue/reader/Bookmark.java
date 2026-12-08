package com.shiyue.reader;

import org.json.JSONObject;

/** A chapter-level bookmark; stores enough text to survive a removed source. */
public final class Bookmark {
    public String id;
    public String bookKey;
    public String bookTitle;
    public String chapterTitle;
    public int chapterIndex;
    public String excerpt = "";
    public long createdAt;

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("id", id);
            json.put("bookKey", bookKey);
            json.put("bookTitle", bookTitle);
            json.put("chapterTitle", chapterTitle);
            json.put("chapterIndex", chapterIndex);
            json.put("excerpt", excerpt);
            json.put("createdAt", createdAt);
        } catch (Exception ignored) {
        }
        return json;
    }

    public static Bookmark fromJson(JSONObject json) {
        if (json == null) return null;
        Bookmark bookmark = new Bookmark();
        bookmark.id = json.optString("id", "");
        bookmark.bookKey = json.optString("bookKey", "");
        bookmark.bookTitle = json.optString("bookTitle", "");
        bookmark.chapterTitle = json.optString("chapterTitle", "");
        bookmark.chapterIndex = json.optInt("chapterIndex", 0);
        bookmark.excerpt = json.optString("excerpt", "");
        bookmark.createdAt = json.optLong("createdAt", 0);
        return bookmark;
    }
}
