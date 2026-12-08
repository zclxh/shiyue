package com.shiyue.reader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Content model shared by the local library and external sources. */
public final class Book {
    public String key;
    public String id;
    public String title;
    public String author;
    public String intro = "";
    public String blurb = "";
    public String quote = "";
    public String era = "";
    public String category = "";
    public String sourceId = Repo.BUILTIN_SOURCE_ID;
    public String sourceName = "拾页经典";
    public String bookUrl = "";
    public String tocUrl = "";
    public String coverUrl = "";
    public boolean local = true;
    public boolean imported = false;
    public boolean featured = false;
    public List<String> tags = new ArrayList<>();
    public List<Chapter> chapters = new ArrayList<>();

    public static Book fromLibrary(JSONObject json) {
        Book book = new Book();
        book.local = true;
        book.id = json.optString("id");
        book.key = "classic:" + book.id;
        book.title = json.optString("title", "未命名");
        book.author = json.optString("author", "佚名");
        book.era = json.optString("era", "");
        book.category = json.optString("category", "");
        book.featured = json.optBoolean("featured", false);
        book.quote = json.optString("quote", "");
        book.blurb = json.optString("blurb", "");
        book.intro = json.optString("intro", "");
        book.bookUrl = "classic:" + book.id;
        book.coverUrl = "";
        book.sourceId = Repo.BUILTIN_SOURCE_ID;
        book.sourceName = "拾页经典";
        JSONArray tags = json.optJSONArray("tags");
        if (tags != null) {
            for (int i = 0; i < tags.length(); i++) {
                String tag = tags.optString(i, "");
                if (!tag.isEmpty()) book.tags.add(tag);
            }
        }
        JSONArray chapters = json.optJSONArray("chapters");
        if (chapters != null) {
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapterJson = chapters.optJSONObject(i);
                if (chapterJson == null) continue;
                Chapter chapter = new Chapter();
                chapter.title = chapterJson.optString("title", "第 " + (i + 1) + " 章");
                chapter.content = chapterJson.optString("content", "");
                chapter.index = i;
                book.chapters.add(chapter);
            }
        }
        return book;
    }

    public static Book fromJson(JSONObject json) {
        Book book = new Book();
        book.key = json.optString("key", "");
        book.id = json.optString("id", book.key);
        book.title = json.optString("title", "未命名");
        book.author = json.optString("author", "佚名");
        book.intro = json.optString("intro", "");
        book.blurb = json.optString("blurb", "");
        book.quote = json.optString("quote", "");
        book.era = json.optString("era", "");
        book.category = json.optString("category", "");
        book.sourceId = json.optString("sourceId", Repo.BUILTIN_SOURCE_ID);
        book.sourceName = json.optString("sourceName", "书源");
        book.bookUrl = json.optString("bookUrl", "");
        book.tocUrl = json.optString("tocUrl", "");
        book.coverUrl = json.optString("coverUrl", "");
        book.local = json.optBoolean("local", false);
        book.imported = json.optBoolean("imported", false);
        book.featured = json.optBoolean("featured", false);
        JSONArray tags = json.optJSONArray("tags");
        if (tags != null) {
            for (int i = 0; i < tags.length(); i++) {
                String tag = tags.optString(i, "");
                if (!tag.isEmpty()) book.tags.add(tag);
            }
        }
        JSONArray chapters = json.optJSONArray("chapters");
        if (chapters != null) {
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject item = chapters.optJSONObject(i);
                if (item == null) continue;
                Chapter chapter = new Chapter();
                chapter.title = item.optString("title", "第 " + (i + 1) + " 章");
                chapter.url = item.optString("url", "");
                chapter.content = item.optString("content", "");
                chapter.index = i;
                book.chapters.add(chapter);
            }
        }
        return book;
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("key", key);
            json.put("id", id);
            json.put("title", title);
            json.put("author", author);
            json.put("intro", intro);
            json.put("blurb", blurb);
            json.put("quote", quote);
            json.put("era", era);
            json.put("category", category);
            json.put("sourceId", sourceId);
            json.put("sourceName", sourceName);
            json.put("bookUrl", bookUrl);
            json.put("tocUrl", tocUrl);
            json.put("coverUrl", coverUrl);
            json.put("local", local);
            json.put("imported", imported);
            json.put("featured", featured);
            JSONArray tagArray = new JSONArray();
            for (String tag : tags) tagArray.put(tag);
            json.put("tags", tagArray);
            JSONArray chapterArray = new JSONArray();
            for (Chapter chapter : chapters) {
                JSONObject item = new JSONObject();
                item.put("title", chapter.title);
                item.put("url", chapter.url == null ? "" : chapter.url);
                if (local) item.put("content", chapter.content == null ? "" : chapter.content);
                chapterArray.put(item);
            }
            json.put("chapters", chapterArray);
        } catch (Exception ignored) {
        }
        return json;
    }

    public int paletteIndex() {
        String seed = (id == null || id.isEmpty()) ? title : id;
        return Math.floorMod(seed.hashCode(), 12);
    }

    public int wordCount() {
        int total = 0;
        for (Chapter chapter : chapters) {
            if (chapter.content != null) total += chapter.content.length();
        }
        return total;
    }

    public int estimatedMinutes() {
        if (wordCount() <= 0 && chapters != null && !chapters.isEmpty()) {
            return Math.max(4, chapters.size() * 4);
        }
        return Math.max(1, Math.round(wordCount() / 380f));
    }

    public String readingTimeLabel() {
        int minutes = estimatedMinutes();
        if (minutes < 60) return "约 " + minutes + " 分钟";
        return "约 " + Math.round(minutes / 60f) + " 小时";
    }

    public boolean hasChapters() {
        return chapters != null && !chapters.isEmpty();
    }

    public Chapter chapterAt(int index) {
        if (chapters == null || chapters.isEmpty()) return null;
        int safe = Math.max(0, Math.min(chapters.size() - 1, index));
        return chapters.get(safe);
    }

    @Override
    public String toString() {
        return title + " / " + author;
    }
}
