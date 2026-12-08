package com.shiyue.reader;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads the offline library once and offers deterministic editorial picks. */
public final class Repo {
    public static final String BUILTIN_SOURCE_ID = "shiyue-classics";
    private static Repo instance;

    private final List<Book> books = new ArrayList<>();
    private final Map<String, Book> byKey = new HashMap<>();
    private final Set<String> categories = new LinkedHashSet<>();

    private Repo(Context context) {
        // Books come only from local imports and user-added sources.
    }

    public static synchronized Repo get(Context context) {
        if (instance == null) instance = new Repo(context.getApplicationContext());
        return instance;
    }

    public List<Book> all() {
        return new ArrayList<>(books);
    }

    public Book byKey(String key) {
        return byKey.get(key);
    }

    public Book byId(String id) {
        return byKey.get("classic:" + id);
    }

    public List<String> categories() {
        return new ArrayList<>(categories);
    }

    public List<Book> featured() {
        List<Book> result = new ArrayList<>();
        for (Book book : books) if (book.featured) result.add(book);
        return result;
    }

    public Book dailyBook() {
        if (books.isEmpty()) return null;
        Calendar calendar = Calendar.getInstance();
        int day = calendar.get(Calendar.DAY_OF_YEAR) + calendar.get(Calendar.YEAR) * 367;
        return books.get(Math.floorMod(day, books.size()));
    }

    public Book nextDailyBook() {
        if (books.isEmpty()) return null;
        Calendar calendar = Calendar.getInstance();
        int day = calendar.get(Calendar.DAY_OF_YEAR) + calendar.get(Calendar.YEAR) * 367;
        return books.get(Math.floorMod(day + 1, books.size()));
    }

    public List<String> initialShelfKeys() {
        List<String> keys = new ArrayList<>();
        for (Book book : books) keys.add(book.key);
        return keys;
    }

    public List<Book> searchLocal(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.CHINA);
        if (q.isEmpty()) return new ArrayList<>();
        List<Scored> scored = new ArrayList<>();
        for (Book book : books) {
            int score = 0;
            String title = book.title.toLowerCase(Locale.CHINA);
            String author = book.author.toLowerCase(Locale.CHINA);
            String meta = (String.join(" ", book.tags) + " " + book.category + " " + book.era).toLowerCase(Locale.CHINA);
            String body = (book.blurb + " " + book.intro + " " + book.quote).toLowerCase(Locale.CHINA);
            if (title.equals(q)) score += 120;
            if (title.contains(q)) score += 60;
            if (author.contains(q)) score += 45;
            if (meta.contains(q)) score += 22;
            if (body.contains(q)) score += 8;
            if (score > 0) scored.add(new Scored(book, score));
        }
        Collections.sort(scored, (a, b) -> {
            if (b.score != a.score) return b.score - a.score;
            return a.book.title.compareTo(b.book.title);
        });
        List<Book> result = new ArrayList<>();
        for (Scored item : scored) result.add(item.book);
        return result;
    }

    public List<Book> byTag(String tag) {
        List<Book> result = new ArrayList<>();
        for (Book book : books) {
            if (book.tags.contains(tag) || book.category.equals(tag)) result.add(book);
        }
        return result;
    }

    public List<Book> byCategory(String category) {
        if (category == null || category.isEmpty() || "全部".equals(category)) return all();
        List<Book> result = new ArrayList<>();
        for (Book book : books) if (category.equals(book.category)) result.add(book);
        return result;
    }

    public List<Book> mood(String mood) {
        List<Book> all = all();
        if (all.isEmpty()) return all;
        switch (mood) {
            case "短一点":
                Collections.sort(all, Comparator.comparingInt(Book::wordCount));
                break;
            case "沉进去":
                Collections.sort(all, (a, b) -> Integer.compare(b.wordCount(), a.wordCount()));
                break;
            case "想家":
                all = filtered("回忆", "自传", "散文");
                break;
            case "看古人":
                all = filtered("诗词", "诗歌", "古文", "文集", "章回", "笔记", "清言", "古典小说");
                break;
            default:
                Collections.shuffle(all, new java.util.Random(daySeed()));
                break;
        }
        return all;
    }

    private List<Book> filtered(String... categoriesOrTags) {
        List<Book> result = new ArrayList<>();
        for (Book book : books) {
            boolean match = false;
            for (String value : categoriesOrTags) {
                if (value.equals(book.category) || book.tags.contains(value)) {
                    match = true;
                    break;
                }
            }
            if (match) result.add(book);
        }
        return result;
    }

    private long daySeed() {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(Calendar.YEAR) * 1000L + calendar.get(Calendar.DAY_OF_YEAR);
    }

    public String todayLabel() {
        return new SimpleDateFormat("M月d日", Locale.CHINA).format(new Date());
    }

    private static final class Scored {
        final Book book;
        final int score;
        Scored(Book book, int score) {
            this.book = book;
            this.score = score;
        }
    }
}
