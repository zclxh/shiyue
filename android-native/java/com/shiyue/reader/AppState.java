package com.shiyue.reader;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Local-first state: shelf, progress, bookmarks, sources, sessions. No account, no network sync. */
public final class AppState {
    private static final String PREFS = "shiyue_native_state";
    private static final String KEY = "state";
    private static final int SCHEMA = 2;
    private static AppState instance;

    private final Context context;
    private final SharedPreferences prefs;
    private final Repo repo;
    private final File importedDir;
    private final Set<String> importedKeys = new LinkedHashSet<>();
    private final Map<String, Book> importedCache = new LinkedHashMap<>();
    private final Set<String> shelf = new LinkedHashSet<>();
    private final Map<String, Progress> progress = new LinkedHashMap<>();
    private final Map<String, Book> remoteBooks = new LinkedHashMap<>();
    private final List<Bookmark> bookmarks = new ArrayList<>();
    private final List<Source> sources = new ArrayList<>();
    private final List<String> recentSearches = new ArrayList<>();
    private final Map<String, Long> sessions = new LinkedHashMap<>();
    private ReaderSettings readerSettings = new ReaderSettings();
    private long totalSeconds;
    private String profileName = "一位读者";

    private AppState(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.repo = Repo.get(this.context);
        this.importedDir = new File(this.context.getFilesDir(), "imported");
        if (!importedDir.isDirectory()) importedDir.mkdirs();
        load();
    }

    public static synchronized AppState get(Context context) {
        if (instance == null) instance = new AppState(context);
        return instance;
    }

    private void seed() {
        shelf.addAll(repo.initialShelfKeys());
        readerSettings = new ReaderSettings();
        save();
    }

    private void load() {
        String raw = prefs.getString(KEY, null);
        if (raw == null) {
            seed();
            return;
        }
        try {
            JSONObject root = new JSONObject(raw);
            JSONArray shelfArray = root.optJSONArray("shelf");
            if (shelfArray != null) {
                for (int i = 0; i < shelfArray.length(); i++) {
                    String key = shelfArray.optString(i, "");
                    if (!key.isEmpty() && !key.startsWith("classic:")) shelf.add(key);
                }
            }
            JSONObject progressJson = root.optJSONObject("progress");
            if (progressJson != null) {
                java.util.Iterator<String> keys = progressJson.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    Progress value = Progress.fromJson(progressJson.optJSONObject(key));
                    if (value != null) progress.put(key, value);
                }
            }
            JSONObject remoteJson = root.optJSONObject("remoteBooks");
            if (remoteJson != null) {
                java.util.Iterator<String> keys = remoteJson.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    Book book = Book.fromJson(remoteJson.optJSONObject(key));
                    if (book != null && book.key != null) remoteBooks.put(key, book);
                }
            }
            JSONArray importedArray = root.optJSONArray("importedKeys");
            if (importedArray != null) {
                for (int i = 0; i < importedArray.length(); i++) {
                    String key = importedArray.optString(i, "");
                    if (key.startsWith("import:")) importedKeys.add(key);
                }
            }
            scanImportedFiles();
            JSONArray bookmarkArray = root.optJSONArray("bookmarks");
            if (bookmarkArray != null) {
                for (int i = 0; i < bookmarkArray.length(); i++) {
                    Bookmark bookmark = Bookmark.fromJson(bookmarkArray.optJSONObject(i));
                    if (bookmark != null) bookmarks.add(bookmark);
                }
            }
            JSONArray sourceArray = root.optJSONArray("sources");
            if (sourceArray != null) {
                for (int i = 0; i < sourceArray.length(); i++) {
                    Source source = Source.fromJson(sourceArray.optJSONObject(i));
                    if (source != null) sources.add(source);
                }
            }
            JSONArray searchArray = root.optJSONArray("recentSearches");
            if (searchArray != null) {
                for (int i = 0; i < searchArray.length(); i++) {
                    String query = searchArray.optString(i, "");
                    if (!query.isEmpty()) recentSearches.add(query);
                }
            }
            readerSettings = ReaderSettings.fromJson(root.optJSONObject("readerSettings"));
            totalSeconds = root.optLong("totalSeconds", 0);
            profileName = root.optString("profileName", "一位读者");
            JSONObject sessionJson = root.optJSONObject("sessions");
            if (sessionJson != null) {
                java.util.Iterator<String> keys = sessionJson.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    sessions.put(key, sessionJson.optLong(key, 0));
                }
            }
            if (shelf.isEmpty()) shelf.addAll(repo.initialShelfKeys());
        } catch (Exception error) {
            shelf.clear();
            shelf.addAll(repo.initialShelfKeys());
        }
    }

    public void save() {
        try {
            JSONObject root = new JSONObject();
            root.put("version", SCHEMA);
            JSONArray shelfArray = new JSONArray();
            for (String key : shelf) shelfArray.put(key);
            root.put("shelf", shelfArray);
            JSONObject progressJson = new JSONObject();
            for (Map.Entry<String, Progress> entry : progress.entrySet()) {
                progressJson.put(entry.getKey(), entry.getValue().toJson());
            }
            root.put("progress", progressJson);
            JSONObject remoteJson = new JSONObject();
            for (Map.Entry<String, Book> entry : remoteBooks.entrySet()) {
                remoteJson.put(entry.getKey(), entry.getValue().toJson());
            }
            root.put("remoteBooks", remoteJson);
            JSONArray importedArray = new JSONArray();
            for (String key : importedKeys) importedArray.put(key);
            root.put("importedKeys", importedArray);
            JSONArray bookmarkArray = new JSONArray();
            for (Bookmark bookmark : bookmarks) bookmarkArray.put(bookmark.toJson());
            root.put("bookmarks", bookmarkArray);
            JSONArray sourceArray = new JSONArray();
            for (Source source : sources) sourceArray.put(source.toJson());
            root.put("sources", sourceArray);
            JSONArray searchArray = new JSONArray();
            for (String query : recentSearches) searchArray.put(query);
            root.put("recentSearches", searchArray);
            root.put("readerSettings", readerSettings.toJson());
            root.put("totalSeconds", totalSeconds);
            root.put("profileName", profileName);
            JSONObject sessionJson = new JSONObject();
            long cutoff = System.currentTimeMillis() - 90L * 86_400_000L;
            for (Map.Entry<String, Long> entry : sessions.entrySet()) {
                sessionJson.put(entry.getKey(), entry.getValue());
            }
            root.put("sessions", sessionJson);
            prefs.edit().putString(KEY, root.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<Book> shelfBooks() {
        List<Book> books = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String key : shelf) {
            Book book = resolve(key);
            if (book == null) {
                missing.add(key);
            } else {
                books.add(book);
            }
        }
        if (!missing.isEmpty()) {
            shelf.removeAll(missing);
            for (String key : missing) {
                if (key.startsWith("import:")) {
                    importedKeys.remove(key);
                    importedCache.remove(key);
                    importedFile(key).delete();
                }
            }
            save();
        }
        return books;
    }

    private void scanImportedFiles() {
        File[] files = importedDir.listFiles();
        if (files == null) return;
        for (File file : files) {
            String name = file.getName();
            if (!name.endsWith(".json")) continue;
            String stem = name.substring(0, name.length() - 5);
            if (!stem.isEmpty()) importedKeys.add("import:" + stem);
        }
    }

    private File importedFile(String key) {
        String stem = key.startsWith("import:") ? key.substring(7) : key;
        return new File(importedDir, stem + ".json");
    }

    private Book loadImported(String key) {
        Book cached = importedCache.get(key);
        if (cached != null) return cached;
        File file = importedFile(key);
        if (!file.isFile()) return null;
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(
                    new FileInputStream(file), StandardCharsets.UTF_8));
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) >= 0) text.append(buffer, 0, read);
            Book book = Book.fromJson(new JSONObject(text.toString()));
            if (book == null || book.key == null || book.key.isEmpty()) return null;
            book.local = true;
            book.imported = true;
            book.sourceId = "local-import";
            book.sourceName = "本地导入";
            importedCache.put(key, book);
            return book;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void importBook(Book book) throws IOException {
        if (book == null) throw new IOException("没有可导入的书籍。");
        if (book.chapters == null || book.chapters.isEmpty()) {
            throw new IOException("这个文件里没有可读的章节。");
        }
        String key = "import:" + UUID.randomUUID().toString();
        book.key = key;
        book.id = book.id == null || book.id.isEmpty() ? key : book.id;
        book.local = true;
        book.imported = true;
        book.sourceId = "local-import";
        book.sourceName = "本地导入";
        if (!importedDir.isDirectory() && !importedDir.mkdirs()) {
            throw new IOException("无法创建本地书库目录。");
        }
        File file = importedFile(key);
        OutputStreamWriter writer = null;
        try {
            writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
            writer.write(book.toJson().toString());
            writer.flush();
        } catch (Exception error) {
            file.delete();
            throw new IOException("写入本地书库失败：" + error.getMessage());
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException ignored) {
                }
            }
        }
        importedKeys.add(key);
        importedCache.put(key, book);
        shelf.add(key);
        save();
    }

    public void removeImportedBook(String key) {
        if (key == null || !key.startsWith("import:")) return;
        importedKeys.remove(key);
        importedCache.remove(key);
        importedFile(key).delete();
        shelf.remove(key);
        progress.remove(key);
        for (int i = bookmarks.size() - 1; i >= 0; i--) {
            if (key.equals(bookmarks.get(i).bookKey)) bookmarks.remove(i);
        }
        save();
    }

    public int importedCount() {
        return importedKeys.size();
    }

    public List<Book> importedBooks() {
        List<Book> books = new ArrayList<>();
        for (String key : new ArrayList<>(importedKeys)) {
            Book book = loadImported(key);
            if (book != null) books.add(book);
        }
        return books;
    }

    public List<Book> searchImported(String query) {
        List<Book> matches = new ArrayList<>();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return matches;
        for (Book book : importedBooks()) {
            String haystack = ((book.title == null ? "" : book.title) + "\n"
                    + (book.author == null ? "" : book.author) + "\n"
                    + (book.intro == null ? "" : book.intro)).toLowerCase(Locale.ROOT);
            if (haystack.contains(needle)) matches.add(book);
        }
        return matches;
    }

    public int shelfCount() {
        return shelfBooks().size();
    }

    public boolean isOnShelf(String key) {
        return shelf.contains(key);
    }

    public boolean isOnShelf(Book book) {
        return book != null && shelf.contains(book.key);
    }

    public void addToShelf(Book book) {
        if (book == null || book.key == null) return;
        shelf.add(book.key);
        if (!book.local) remoteBooks.put(book.key, book);
        save();
    }

    public void removeFromShelf(String key) {
        shelf.remove(key);
        save();
    }

    public void rememberBook(Book book) {
        if (book == null || book.key == null || book.local) return;
        remoteBooks.put(book.key, book);
        save();
    }

    public Book resolve(String key) {
        if (key == null) return null;
        Book local = repo.byKey(key);
        if (local != null) return local;
        if (key.startsWith("import:")) {
            Book imported = loadImported(key);
            if (imported != null) return imported;
        }
        return remoteBooks.get(key);
    }

    public Progress progress(String key) {
        return progress.get(key);
    }

    public Progress progress(Book book) {
        return book == null ? null : progress.get(book.key);
    }

    public int percent(Book book) {
        Progress value = progress(book);
        return value == null ? 0 : Math.round(value.overall(book) * 100f);
    }

    public void saveProgress(Book book, int chapterIndex, float fraction, boolean finished) {
        if (book == null) return;
        Progress value = progress.get(book.key);
        if (value == null) {
            value = new Progress();
            progress.put(book.key, value);
        }
        value.chapterIndex = Math.max(0, chapterIndex);
        value.chapterProgress = Math.max(0f, Math.min(1f, fraction));
        Chapter chapter = book.chapterAt(chapterIndex);
        value.chapterTitle = chapter != null ? chapter.title : "";
        value.updatedAt = System.currentTimeMillis();
        value.finished = finished;
        save();
    }

    public void markBookOpened(Book book) {
        if (book == null) return;
        Progress value = progress.get(book.key);
        if (value == null) {
            value = new Progress();
            value.chapterIndex = 0;
            value.chapterProgress = 0;
            value.chapterTitle = book.hasChapters() ? book.chapters.get(0).title : "";
            value.updatedAt = System.currentTimeMillis();
            progress.put(book.key, value);
            save();
        }
    }

    public Book continueBook() {
        List<Book> books = shelfBooks();
        Book latest = null;
        long latestTime = -1;
        for (Book book : books) {
            Progress value = progress.get(book.key);
            if (value == null) continue;
            if (value.overall(book) >= 0.985f) continue;
            if (value.updatedAt > latestTime) {
                latestTime = value.updatedAt;
                latest = book;
            }
        }
        if (latest != null) return latest;
        for (Book book : books) {
            Progress value = progress.get(book.key);
            if (value != null && value.updatedAt > latestTime) {
                latestTime = value.updatedAt;
                latest = book;
            }
        }
        if (latest != null) return latest;
        if (!books.isEmpty()) return books.get(0);
        return repo.dailyBook();
    }

    public List<Book> recentBooks(int limit) {
        List<Book> books = new ArrayList<>();
        List<Map.Entry<String, Progress>> entries = new ArrayList<>(progress.entrySet());
        Collections.sort(entries, (a, b) -> Long.compare(b.getValue().updatedAt, a.getValue().updatedAt));
        for (Map.Entry<String, Progress> entry : entries) {
            Book book = resolve(entry.getKey());
            if (book != null) books.add(book);
            if (books.size() >= limit) break;
        }
        return books;
    }

    public void recordReadingSeconds(long seconds) {
        if (seconds <= 0) return;
        totalSeconds += seconds;
        String today = todayKey();
        sessions.put(today, sessions.getOrDefault(today, 0L) + seconds);
        save();
    }

    public long totalSeconds() {
        return totalSeconds;
    }

    public int totalMinutes() {
        return Math.round(totalSeconds / 60f);
    }

    public long todaySeconds() {
        return sessions.getOrDefault(todayKey(), 0L);
    }

    public List<DayStat> weekStats() {
        List<DayStat> result = new ArrayList<>();
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, -6);
        String[] names = {"日", "一", "二", "三", "四", "五", "六"};
        for (int i = 0; i < 7; i++) {
            String key = Ui.dayKey(calendar.getTimeInMillis());
            DayStat stat = new DayStat();
            stat.key = key;
            stat.label = names[calendar.get(Calendar.DAY_OF_WEEK) - 1];
            stat.seconds = sessions.getOrDefault(key, 0L);
            stat.today = i == 6;
            result.add(stat);
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        return result;
    }

    public long weekSeconds() {
        long total = 0;
        for (DayStat stat : weekStats()) total += stat.seconds;
        return total;
    }

    public int streakDays() {
        int streak = 0;
        Calendar calendar = Calendar.getInstance();
        if (sessions.getOrDefault(todayKey(), 0L) <= 0) {
            calendar.add(Calendar.DAY_OF_YEAR, -1);
        }
        for (int i = 0; i < 365; i++) {
            String key = Ui.dayKey(calendar.getTimeInMillis());
            if (sessions.getOrDefault(key, 0L) >= 60) {
                streak++;
                calendar.add(Calendar.DAY_OF_YEAR, -1);
            } else {
                break;
            }
        }
        return streak;
    }

    public int finishedCount() {
        int finished = 0;
        for (Book book : shelfBooks()) {
            Progress value = progress.get(book.key);
            if (value != null && value.overall(book) >= 0.985f) finished++;
        }
        return finished;
    }

    private String todayKey() {
        return Ui.dayKey(System.currentTimeMillis());
    }

    public boolean toggleBookmark(Book book, int chapterIndex, String excerpt) {
        if (book == null) return false;
        for (int i = 0; i < bookmarks.size(); i++) {
            Bookmark item = bookmarks.get(i);
            if (book.key.equals(item.bookKey) && item.chapterIndex == chapterIndex) {
                bookmarks.remove(i);
                save();
                return false;
            }
        }
        Bookmark bookmark = new Bookmark();
        bookmark.id = "bm-" + System.currentTimeMillis();
        bookmark.bookKey = book.key;
        bookmark.bookTitle = book.title;
        Chapter chapter = book.chapterAt(chapterIndex);
        bookmark.chapterTitle = chapter == null ? "" : chapter.title;
        bookmark.chapterIndex = chapterIndex;
        bookmark.excerpt = excerpt == null ? "" : excerpt;
        bookmark.createdAt = System.currentTimeMillis();
        bookmarks.add(0, bookmark);
        save();
        return true;
    }

    public boolean hasBookmark(String bookKey, int chapterIndex) {
        for (Bookmark bookmark : bookmarks) {
            if (bookmark.bookKey.equals(bookKey) && bookmark.chapterIndex == chapterIndex) return true;
        }
        return false;
    }

    public List<Bookmark> bookmarks() {
        return new ArrayList<>(bookmarks);
    }

    public void removeBookmark(String id) {
        for (int i = 0; i < bookmarks.size(); i++) {
            if (bookmarks.get(i).id.equals(id)) {
                bookmarks.remove(i);
                save();
                return;
            }
        }
    }

    public List<Source> sources() {
        return new ArrayList<>(sources);
    }

    public List<Source> enabledSources() {
        List<Source> result = new ArrayList<>();
        for (Source source : sources) if (source.enabled) result.add(source);
        return result;
    }

    public Source source(String id) {
        for (Source source : sources) if (source.id.equals(id)) return source;
        return null;
    }

    public void addSource(Source source) {
        if (source == null) return;
        for (int i = 0; i < sources.size(); i++) {
            if (sources.get(i).id.equals(source.id)) {
                sources.set(i, source);
                save();
                return;
            }
        }
        sources.add(source);
        save();
    }

    public void removeSource(String id) {
        for (int i = 0; i < sources.size(); i++) {
            if (sources.get(i).id.equals(id)) {
                sources.remove(i);
                save();
                return;
            }
        }
    }

    public void setSourceEnabled(String id, boolean enabled) {
        Source source = source(id);
        if (source == null) return;
        source.enabled = enabled;
        save();
    }

    public ReaderSettings readerSettings() {
        return readerSettings.copy();
    }

    public void setReaderSettings(ReaderSettings settings) {
        readerSettings = settings.copy();
        save();
    }

    public List<String> recentSearches() {
        return new ArrayList<>(recentSearches);
    }

    public void rememberSearch(String query) {
        String value = query == null ? "" : query.trim();
        if (value.isEmpty()) return;
        recentSearches.remove(value);
        recentSearches.add(0, value);
        while (recentSearches.size() > 6) recentSearches.remove(recentSearches.size() - 1);
        save();
    }

    public void clearRecentSearches() {
        recentSearches.clear();
        save();
    }

    public String profileName() {
        return profileName;
    }

    public void setProfileName(String name) {
        if (name == null || name.trim().isEmpty()) return;
        profileName = name.trim();
        save();
    }

    public void resetEverything() {
        shelf.clear();
        progress.clear();
        remoteBooks.clear();
        bookmarks.clear();
        sources.clear();
        recentSearches.clear();
        sessions.clear();
        importedCache.clear();
        importedKeys.clear();
        File[] files = importedDir.listFiles();
        if (files != null) {
            for (File file : files) file.delete();
        }
        totalSeconds = 0;
        readerSettings = new ReaderSettings();
        profileName = "一位读者";
        shelf.addAll(repo.initialShelfKeys());
        save();
    }

    public static final class DayStat {
        public String key;
        public String label;
        public long seconds;
        public boolean today;
    }
}
