package com.shiyue.reader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rule-driven source engine. It never executes source JavaScript. */
public final class SourceEngine {
    private static final int MAX_RESULTS = 50;
    private static final int MAX_CHAPTERS = 2000;
    private static final int MAX_BODY = 6 * 1024 * 1024;

    public static class SourceException extends Exception {
        public SourceException(String message) {
            super(message);
        }

        public SourceException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static final class ImportResult {
        public final List<Source> sources = new ArrayList<>();
        public final List<String> errors = new ArrayList<>();
    }

    public static final class SearchResult {
        public final Source source;
        public final List<Book> books;
        public final long elapsedMs;

        SearchResult(Source source, List<Book> books, long elapsedMs) {
            this.source = source;
            this.books = books;
            this.elapsedMs = elapsedMs;
        }
    }

    private SourceEngine() {}

    // ---------------------------------------------------------------------
    // Import / normalization
    // ---------------------------------------------------------------------

    public static ImportResult importSources(String text) throws SourceException {
        String raw = text == null ? "" : text.trim();
        if (raw.startsWith("\uFEFF")) raw = raw.substring(1);
        if (!raw.startsWith("[") && !raw.startsWith("{")) {
            throw new SourceException("需要拾页或 Legado JSON 配置。网页链接及 Venera JavaScript 漫画源不能直接导入。");
        }
        Object parsed;
        try {
            parsed = raw.startsWith("[") ? new JSONArray(raw) : new JSONObject(raw);
        } catch (Exception error) {
            throw new SourceException("JSON 解析失败。检查引号、逗号和括号是否完整。", error);
        }
        List<Object> items = new ArrayList<>();
        if (parsed instanceof JSONArray) {
            JSONArray array = (JSONArray) parsed;
            for (int i = 0; i < array.length(); i++) items.add(array.opt(i));
        } else {
            JSONObject object = (JSONObject) parsed;
            JSONArray array = object.optJSONArray("sources");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) items.add(array.opt(i));
            } else {
                items.add(object);
            }
        }
        ImportResult result = new ImportResult();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            if (!(item instanceof JSONObject)) {
                result.errors.add("第 " + (i + 1) + " 个书源不是 JSON 对象。");
                continue;
            }
            try {
                Source source = normalize((JSONObject) item);
                validate(source);
                String baseId = source.id;
                int suffix = 2;
                while (ids.contains(source.id)) source.id = baseId + "-" + suffix++;
                ids.add(source.id);
                result.sources.add(source);
            } catch (SourceException error) {
                result.errors.add("第 " + (i + 1) + " 个书源：" + error.getMessage());
            }
        }
        if (result.sources.isEmpty()) {
            throw new SourceException(result.errors.isEmpty() ? "没有可用的书源。" : result.errors.get(0));
        }
        return result;
    }

    public static Source normalize(JSONObject raw) throws SourceException {
        if (raw == null) throw new SourceException("书源不是有效的 JSON 对象。");
        boolean legado = raw.has("bookSourceName") || raw.has("bookSourceUrl")
                || raw.has("ruleSearch") || raw.has("ruleToc");
        JSONObject config = legado ? adaptLegado(raw) : adaptNative(raw);
        String name = config.optString("name", "").trim();
        if (name.isEmpty()) throw new SourceException("缺少书源名称。");
        String baseUrl = config.optString("baseUrl", "").trim();
        if (baseUrl.isEmpty()) throw new SourceException("缺少书源地址 baseUrl。");
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw new SourceException("书源地址必须是完整的 http(s) 地址。");
        }
        String engine = config.optString("engine", "html");
        if (!"json".equals(engine)) engine = "html";

        Source source = new Source();
        source.name = name;
        source.icon = config.optString("icon", name.substring(0, 1));
        if (source.icon.isEmpty()) source.icon = name.substring(0, 1);
        source.description = config.optString("description", "");
        source.baseUrl = baseUrl;
        source.engine = engine;
        source.legacy = legado;
        source.enabled = true;
        source.id = config.optString("id", "");
        if (source.id.isEmpty()) source.id = slug(name) + "-" + Integer.toHexString(baseUrl.hashCode());
        source.config = config;
        putQuiet(source.config, "id", source.id);
        putQuiet(source.config, "name", name);
        putQuiet(source.config, "baseUrl", baseUrl);
        putQuiet(source.config, "engine", engine);
        JSONArray warnings = config.optJSONArray("warnings");
        if (warnings != null) {
            for (int i = 0; i < warnings.length(); i++) {
                String warning = warnings.optString(i, "");
                if (!warning.isEmpty()) source.warnings.add(warning);
            }
        }
        return source;
    }

    private static JSONObject adaptNative(JSONObject raw) throws SourceException {
        JSONObject config = new JSONObject();
        try {
            Iterator<String> keys = raw.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                config.put(key, raw.opt(key));
            }
            config.put("format", "shiyue-source");
            config.put("version", 1);
            String engine = raw.optString("engine", raw.optString("type", "html"));
            config.put("engine", "json".equals(engine) ? "json" : "html");
            String name = raw.optString("name", raw.optString("sourceName", raw.optString("title", "")));
            config.put("name", name);
            String baseUrl = raw.optString("baseUrl", raw.optString("url", raw.optString("sourceUrl", "")));
            config.put("baseUrl", baseUrl);
            JSONObject search = raw.optJSONObject("search");
            if (search == null) throw new SourceException("缺少搜索规则 search。");
            JSONObject normalizedSearch = copySection(search);
            normalizedSearch.put("url", search.optString("url", ""));
            normalizedSearch.put("list", search.optString("list", ""));
            JSONObject fields = pickFields(search);
            normalizedSearch.put("fields", fields);
            config.put("search", normalizedSearch);
            JSONObject detail = raw.optJSONObject("detail");
            if (detail != null) {
                JSONObject normalizedDetail = copySection(detail);
                normalizedDetail.put("url", detail.optString("url", "{{bookUrl}}"));
                normalizedDetail.put("fields", pickFields(detail));
                config.put("detail", normalizedDetail);
            }
            JSONObject toc = raw.optJSONObject("toc");
            if (toc == null) throw new SourceException("缺少目录规则 toc。");
            JSONObject normalizedToc = copySection(toc);
            normalizedToc.put("url", toc.optString("url", "{{tocUrl}}"));
            normalizedToc.put("list", toc.optString("list", ""));
            JSONObject tocFields = new JSONObject();
            JSONObject rawTocFields = toc.optJSONObject("fields");
            tocFields.put("name", rawTocFields == null ? toc.optString("name", "@text") : rawTocFields.optString("name", toc.optString("name", "@text")));
            tocFields.put("url", rawTocFields == null ? toc.optString("urlField", toc.optString("chapterUrl", "@href")) : rawTocFields.optString("url", toc.optString("chapterUrl", "@href")));
            normalizedToc.put("fields", tocFields);
            config.put("toc", normalizedToc);
            JSONObject content = raw.optJSONObject("content");
            if (content == null) throw new SourceException("缺少正文规则 content。");
            JSONObject normalizedContent = copySection(content);
            normalizedContent.put("url", content.optString("url", "{{chapterUrl}}"));
            String rule = content.optString("rule", content.optString("content", content.optString("selector", "")));
            normalizedContent.put("rule", rule);
            config.put("content", normalizedContent);
            JSONObject headers = raw.optJSONObject("headers");
            if (headers != null) config.put("headers", headers);
            return config;
        } catch (SourceException error) {
            throw error;
        } catch (Exception error) {
            throw new SourceException("书源字段格式错误：" + error.getMessage(), error);
        }
    }


    private static void putQuiet(JSONObject object, String key, Object value) {
        try {
            object.put(key, value);
        } catch (Exception ignored) {
        }
    }

    private static JSONObject copySection(JSONObject source) {
        JSONObject copy = new JSONObject();
        Iterator<String> keys = source.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            putQuiet(copy, key, source.opt(key));
        }
        return copy;
    }

    private static JSONObject pickFields(JSONObject section) {
        JSONObject fields = section.optJSONObject("fields");
        if (fields == null) fields = section.optJSONObject("rule");
        if (fields == null) fields = new JSONObject();
        JSONObject normalized = new JSONObject();
        String[][] names = {
                {"name", "name"}, {"author", "author"}, {"cover", "cover"}, {"coverUrl", "cover"},
                {"intro", "intro"}, {"description", "intro"}, {"kind", "kind"}, {"tags", "kind"},
                {"bookUrl", "bookUrl"}, {"url", "bookUrl"}, {"tocUrl", "tocUrl"}
        };
        for (String[] pair : names) {
            if (normalized.has(pair[1])) continue;
            String value = fields.optString(pair[0], "");
            if (value.isEmpty() && fields != section) value = section.optString(pair[0], "");
            if (!value.isEmpty()) putQuiet(normalized, pair[1], value);
        }
        return normalized;
    }

    private static JSONObject adaptLegado(JSONObject raw) throws SourceException {
        try {
            JSONObject config = new JSONObject();
            config.put("format", "shiyue-source");
            config.put("version", 1);
            config.put("engine", detectLegadoEngine(raw));
            config.put("legacy", true);
            String name = raw.optString("bookSourceName", raw.optString("name", "")).trim();
            config.put("name", name);
            String baseUrl = raw.optString("bookSourceUrl", raw.optString("baseUrl", "")).trim();
            config.put("baseUrl", baseUrl);
            config.put("description", raw.optString("bookSourceComment", raw.optString("comment", "从 Legado 格式兼容导入。")));
            config.put("icon", name.isEmpty() ? "书" : name.substring(0, 1));
            JSONArray warnings = new JSONArray();
            String headerText = raw.optString("header", "");
            if (!headerText.isEmpty()) {
                try {
                    config.put("headers", new JSONObject(headerText));
                } catch (Exception ignored) {
                }
            }
            String searchUrl = stripUrlOptions(raw.optString("searchUrl", ""));
            searchUrl = searchUrl.replace("{{key}}", "{{keyword}}")
                    .replace("{{searchKey}}", "{{keyword}}")
                    .replace("searchKey=", "{{keyword}}=");
            if (!searchUrl.contains("{{keyword}}")) {
                warnings.put("搜索地址未包含 {{keyword}} 占位符，可能无法传入关键词。");
            }
            JSONObject rs = raw.optJSONObject("ruleSearch");
            if (rs == null) rs = new JSONObject();
            JSONObject search = new JSONObject();
            search.put("url", searchUrl);
            String bookList = cleanLegadoRule(rs.optString("bookList", ""), warnings);
            search.put("list", bookList);
            JSONObject sfields = new JSONObject();
            sfields.put("name", cleanLegadoRule(rs.optString("name", "class.name@tag.a@text"), warnings));
            sfields.put("author", cleanLegadoRule(rs.optString("author", "class.author@text"), warnings));
            sfields.put("cover", cleanLegadoRule(rs.optString("coverUrl", rs.optString("cover", "")), warnings));
            sfields.put("intro", cleanLegadoRule(rs.optString("intro", ""), warnings));
            sfields.put("kind", cleanLegadoRule(rs.optString("kind", ""), warnings));
            sfields.put("bookUrl", cleanLegadoRule(rs.optString("bookUrl", "class.name@tag.a@href"), warnings));
            search.put("fields", sfields);
            config.put("search", search);

            // Legado's static discovery URLs use the same result-field vocabulary.
            JSONObject re = raw.optJSONObject("ruleExplore");
            String exploreUrl = raw.optString("exploreUrl", "").trim();
            JSONArray explore = new JSONArray();
            if (re != null && !exploreUrl.isEmpty() && !exploreUrl.contains("@js:")
                    && !exploreUrl.contains("<js>")) {
                JSONArray links = null;
                if (exploreUrl.startsWith("[")) {
                    try { links = new JSONArray(exploreUrl); }
                    catch (Exception ignored) {
                        links = new JSONArray();
                        warnings.put("发现地址不是静态 JSON 列表，已跳过发现配置。");
                    }
                }
                String[] lines = exploreUrl.split("&&|\\r?\\n");
                int count = links == null ? lines.length : links.length();
                for (int i = 0; i < count; i++) {
                    String title = "热门";
                    String link;
                    if (links != null) {
                        JSONObject entry = links.optJSONObject(i);
                        if (entry == null) continue;
                        title = entry.optString("title", "热门");
                        link = entry.optString("url", "");
                    } else {
                        String[] parts = lines[i].split("::", 2);
                        if (parts.length == 2) title = parts[0].trim();
                        link = parts[parts.length - 1].trim();
                    }
                    if (link.isEmpty()) continue;
                    JSONObject section = new JSONObject();
                    section.put("title", title);
                    section.put("url", stripUrlOptions(link));
                    section.put("list", cleanLegadoRule(re.optString("bookList", ""), warnings));
                    JSONObject fields = new JSONObject();
                    for (String field : new String[]{"name", "author", "intro", "kind", "bookUrl"})
                        fields.put(field, cleanLegadoRule(re.optString(field, ""), warnings));
                    fields.put("cover", cleanLegadoRule(re.optString("coverUrl", ""), warnings));
                    section.put("fields", fields);
                    explore.put(section);
                }
            }
            config.put("explore", explore);

            JSONObject rb = raw.optJSONObject("ruleBookInfo");
            if (rb != null) {
                JSONObject detail = new JSONObject();
                detail.put("url", "{{bookUrl}}");
                JSONObject dfields = new JSONObject();
                dfields.put("name", cleanLegadoRule(rb.optString("name", "class.bookname@tag.h1@text"), warnings));
                dfields.put("author", cleanLegadoRule(rb.optString("author", ""), warnings));
                dfields.put("cover", cleanLegadoRule(rb.optString("coverUrl", rb.optString("cover", "")), warnings));
                dfields.put("intro", cleanLegadoRule(rb.optString("intro", ""), warnings));
                dfields.put("kind", cleanLegadoRule(rb.optString("kind", ""), warnings));
                dfields.put("tocUrl", cleanLegadoRule(rb.optString("tocUrl", ""), warnings));
                detail.put("fields", dfields);
                config.put("detail", detail);
            }

            JSONObject rt = raw.optJSONObject("ruleToc");
            if (rt == null) rt = new JSONObject();
            JSONObject toc = new JSONObject();
            toc.put("url", "{{tocUrl}}");
            toc.put("list", cleanLegadoRule(rt.optString("chapterList", ""), warnings));
            JSONObject tfields = new JSONObject();
            tfields.put("name", cleanLegadoRule(rt.optString("chapterName", "@text"), warnings));
            tfields.put("url", cleanLegadoRule(rt.optString("chapterUrl", "@href"), warnings));
            toc.put("fields", tfields);
            config.put("toc", toc);

            JSONObject rc = raw.optJSONObject("ruleContent");
            if (rc == null) rc = new JSONObject();
            JSONObject content = new JSONObject();
            content.put("url", "{{chapterUrl}}");
            content.put("rule", cleanLegadoRule(rc.optString("content", ""), warnings));
            config.put("content", content);
            config.put("warnings", warnings);
            return config;
        } catch (Exception error) {
            if (error instanceof SourceException) throw (SourceException) error;
            throw new SourceException("Legado 书源转换失败：" + error.getMessage(), error);
        }
    }

    private static String detectLegadoEngine(JSONObject raw) {
        String json = raw.toString();
        if (json.contains("@json:") || json.matches("(?s).*\"\\s*([A-Za-z0-9_]+\\.)+[A-Za-z0-9_]+\\s*\".*")) {
            return "json";
        }
        return "html";
    }

    private static String stripUrlOptions(String url) {
        if (url == null) return "";
        String value = url.trim();
        int comma = value.indexOf(",{");
        if (comma > 0) value = value.substring(0, comma);
        return value;
    }

    private static String cleanLegadoRule(String rule, JSONArray warnings) {
        if (rule == null) return "";
        String value = rule.trim();
        if (value.isEmpty()) return "";
        if (value.startsWith("@js:") || value.startsWith("<js>") || value.contains("java.")) {
            warnings.put("检测到 JavaScript 规则，已忽略；应用不会执行书源脚本。");
            return "";
        }
        if (value.startsWith("@css:")) value = value.substring(5).trim();
        value = value.replaceAll("(^|[\\s>+~])tag\\.([A-Za-z0-9_-]+)", "$1$2");
        value = value.replaceAll("(^|[\\s>+~])class\\.([A-Za-z0-9_-]+)", "$1.$2");
        value = value.replaceAll("(^|[\\s>+~])id\\.([A-Za-z0-9_-]+)", "$1#$2");
        value = value.replaceAll("@tag\\.([A-Za-z0-9_-]+)", " $1");
        value = value.replaceAll("^tag\\.([A-Za-z0-9_-]+)", "$1");
        value = value.replaceAll("^class\\.([A-Za-z0-9_-]+)", ".$1");
        value = value.replaceAll("^id\\.([A-Za-z0-9_-]+)", "#$1");
        value = value.replace("&&", " ");
        return value.trim();
    }

    public static void validate(Source source) throws SourceException {
        if (source == null) throw new SourceException("书源为空。");
        JSONObject config = source.config;
        JSONObject search = config.optJSONObject("search");
        if (search == null || search.optString("url").isEmpty()) throw new SourceException("缺少搜索地址。");
        if (search.optString("list").isEmpty()) throw new SourceException("缺少搜索结果列表规则。");
        JSONObject fields = search.optJSONObject("fields");
        if (fields == null || fields.optString("name").isEmpty()) throw new SourceException("缺少书名解析规则。");
        if (fields.optString("bookUrl").isEmpty()) throw new SourceException("缺少详情页链接规则。");
        JSONObject toc = config.optJSONObject("toc");
        if (toc == null || toc.optString("list").isEmpty()) throw new SourceException("缺少目录列表规则。");
        JSONObject tocFields = toc.optJSONObject("fields");
        if (tocFields == null || tocFields.optString("name").isEmpty() || tocFields.optString("url").isEmpty()) {
            throw new SourceException("缺少章节标题或链接规则。");
        }
        JSONObject content = config.optJSONObject("content");
        if (content == null || content.optString("rule").isEmpty()) throw new SourceException("缺少正文规则。");
    }

    // ---------------------------------------------------------------------
    // Fetching
    // ---------------------------------------------------------------------

    public static SearchResult search(Source source, String keyword) throws SourceException {
        long started = System.currentTimeMillis();
        if (source == null) throw new SourceException("书源不存在。");
        if (keyword == null || keyword.trim().isEmpty()) throw new SourceException("请输入搜索关键词。");
        JSONObject search = source.config.optJSONObject("search");
        if (search == null) throw new SourceException("该书源没有搜索规则。");
        JSONObject vars = baseVars(source);
        putQuiet(vars, "keyword", keyword.trim());
        putQuiet(vars, "page", "1");
        return fetchBookList(source, search, vars, started);
    }

    public static List<JSONObject> exploreSections(Source source) {
        List<JSONObject> sections = new ArrayList<>();
        if (source == null) return sections;
        JSONArray array = source.config.optJSONArray("explore");
        JSONObject single = source.config.optJSONObject("explore");
        if (single != null) sections.add(single);
        if (array != null) for (int i = 0; i < array.length(); i++) {
            JSONObject section = array.optJSONObject(i);
            if (section != null) sections.add(section);
        }
        return sections;
    }

    public static SearchResult explore(Source source, JSONObject section, int page) throws SourceException {
        if (source == null || section == null) throw new SourceException("该书源没有推荐规则。");
        if (page < 1) throw new SourceException("页码无效。");
        JSONObject normalized = copySection(section);
        JSONObject fields = pickFields(section);
        putQuiet(normalized, "fields", fields);
        if (section.optString("url").isEmpty() || section.optString("list").isEmpty()
                || fields.optString("name").isEmpty() || fields.optString("bookUrl").isEmpty())
            throw new SourceException("推荐规则不完整，请更新书源的榜单地址和解析规则。");
        JSONObject vars = baseVars(source);
        putQuiet(vars, "page", Integer.toString(page));
        return fetchBookList(source, normalized, vars, System.currentTimeMillis());
    }

    private static SearchResult fetchBookList(Source source, JSONObject search, JSONObject vars,
            long started) throws SourceException {
        String url = interpolate(search.optString("url"), vars);
        Response response = fetch(url, headers(source), source);
        Object root = parseBody(source, response.text);
        List<Object> nodes = listNodes(root, search.optString("list"), source.engine);
        JSONObject fields = search.optJSONObject("fields");
        List<Book> books = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < nodes.size() && books.size() < MAX_RESULTS; i++) {
            try {
                Book book = mapResult(source, root, nodes.get(i), fields, response.url);
                if (book != null && !book.bookUrl.isEmpty() && seen.add(book.bookUrl)) books.add(book);
            } catch (Exception ignored) {
            }
        }
        return new SearchResult(source, books, System.currentTimeMillis() - started);
    }

    public static Book fetchDetail(Source source, Book candidate) throws SourceException {
        if (source == null) throw new SourceException("书源不存在。");
        if (candidate == null) throw new SourceException("没有可打开的书。");
        JSONObject vars = baseVars(source);
        putQuiet(vars, "bookUrl", candidate.bookUrl == null ? "" : candidate.bookUrl);
        putQuiet(vars, "tocUrl", candidate.bookUrl == null ? "" : candidate.bookUrl);
        Book book = candidate;
        JSONObject detail = source.config.optJSONObject("detail");
        String tocUrl = candidate.bookUrl;
        if (detail != null) {
            String detailUrl = interpolate(detail.optString("url", "{{bookUrl}}"), vars);
            Response response = fetch(detailUrl, headers(source), source);
            Object root = parseBody(source, response.text);
            JSONObject fields = detail.optJSONObject("fields");
            Book fetched = new Book();
            fetched.key = candidate.key;
            fetched.id = candidate.id;
            fetched.sourceId = source.id;
            fetched.sourceName = source.name;
            fetched.local = false;
            fetched.bookUrl = candidate.bookUrl;
            fetched.title = cleanTitle(extractText(root, opt(fields, "name"), source.engine), candidate.title);
            fetched.author = cleanSpace(extractText(root, opt(fields, "author"), source.engine));
            if (fetched.author.isEmpty()) fetched.author = candidate.author;
            fetched.coverUrl = "";
            fetched.coverUrl = absolute(extractText(root, opt(fields, "cover"), source.engine), response.url);
            fetched.intro = cleanSpace(extractText(root, opt(fields, "intro"), source.engine));
            if (fetched.intro.isEmpty()) fetched.intro = candidate.intro;
            fetched.blurb = fetched.intro;
            fetched.tags = splitTags(extractText(root, opt(fields, "kind"), source.engine));
            if (fetched.tags.isEmpty()) fetched.tags = candidate.tags;
            String ruleToc = extractText(root, opt(fields, "tocUrl"), source.engine);
            if (ruleToc != null && !ruleToc.trim().isEmpty()) {
                tocUrl = absolute(ruleToc, response.url);
            }
            book = fetched;
        } else {
            book = copyCandidate(candidate, source);
        }
        putQuiet(vars, "tocUrl", tocUrl);
        JSONObject toc = source.config.optJSONObject("toc");
        if (toc == null) throw new SourceException("该书源没有目录规则。");
        String tocRequest = interpolate(toc.optString("url", "{{tocUrl}}"), vars);
        if (tocRequest.isEmpty()) tocRequest = tocUrl;
        Response tocResponse = fetch(tocRequest, headers(source), source);
        Object tocRoot = parseBody(source, tocResponse.text);
        List<Object> nodes = listNodes(tocRoot, toc.optString("list"), source.engine);
        JSONObject fields = toc.optJSONObject("fields");
        Set<String> seen = new HashSet<>();
        List<Chapter> chapters = new ArrayList<>();
        for (Object node : nodes) {
            try {
                String title = cleanSpace(extractText(node, opt(fields, "name"), source.engine));
                String rawUrl = extractText(node, opt(fields, "url"), source.engine);
                String chapterUrl = absolute(rawUrl, tocResponse.url);
                if (title.isEmpty() || chapterUrl.isEmpty() || !seen.add(chapterUrl)) continue;
                Chapter chapter = new Chapter();
                chapter.title = title.length() > 160 ? title.substring(0, 160) : title;
                chapter.url = chapterUrl;
                chapter.index = chapters.size();
                chapters.add(chapter);
                if (chapters.size() >= MAX_CHAPTERS) break;
            } catch (Exception ignored) {
            }
        }
        if (chapters.isEmpty()) {
            throw new SourceException("没有解析到目录。检查书源的目录规则，或换一个源。");
        }
        book.chapters = chapters;
        book.tocUrl = tocUrl;
        book.local = false;
        book.sourceName = source.name;
        return book;
    }

    public static String fetchChapter(Source source, Book book, int chapterIndex) throws SourceException {
        if (source == null) throw new SourceException("书源不存在。");
        if (book == null || book.chapters == null || book.chapters.isEmpty()) throw new SourceException("这本书还没有目录。");
        Chapter chapter = book.chapterAt(chapterIndex);
        JSONObject content = source.config.optJSONObject("content");
        if (content == null) throw new SourceException("该书源没有正文规则。");
        JSONObject vars = baseVars(source);
        putQuiet(vars, "bookUrl", book.bookUrl == null ? "" : book.bookUrl);
        putQuiet(vars, "tocUrl", book.tocUrl == null ? "" : book.tocUrl);
        putQuiet(vars, "chapterUrl", chapter == null ? "" : chapter.url);
        putQuiet(vars, "chapterTitle", chapter == null ? "" : chapter.title);
        String url = interpolate(content.optString("url", "{{chapterUrl}}"), vars);
        Response response = fetch(url, headers(source), source);
        Object root = parseBody(source, response.text);
        String raw = extractText(root, content.optString("rule"), source.engine);
        if (raw == null || raw.trim().isEmpty()) {
            throw new SourceException("正文是空的。可能是规则不匹配，或这一章需要登录。");
        }
        String text;
        if (raw.contains("<") && raw.contains(">")) {
            text = Html.text(Html.parse(raw));
        } else {
            text = raw;
        }
        JSONArray filters = content.optJSONArray("filter");
        if (filters != null) {
            for (int i = 0; i < filters.length(); i++) {
                String pattern = filters.optString(i, "");
                if (pattern.isEmpty()) continue;
                try {
                    text = text.replaceAll(pattern, "");
                } catch (Exception ignored) {
                }
            }
        }
        text = text.replace("\r", "")
                .replaceAll("[\\t ]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        if (text.length() < 12) throw new SourceException("解析到的正文太短。也许触发了站点验证。");
        return text;
    }

    public static int test(Source source) throws SourceException {
        SearchResult result = search(source, "书");
        return result.books.size();
    }

    private static Book mapResult(Source source, Object root, Object node, JSONObject fields, String pageUrl) throws SourceException {
        String title = cleanTitle(extractText(node, opt(fields, "name"), source.engine), "");
        if (title.isEmpty()) return null;
        Book book = new Book();
        book.local = false;
        book.sourceId = source.id;
        book.sourceName = source.name;
        book.title = title;
        String author = cleanSpace(extractText(node, opt(fields, "author"), source.engine));
        book.author = author.isEmpty() ? "佚名" : author;
        book.intro = cleanSpace(extractText(node, opt(fields, "intro"), source.engine));
        if (book.intro.length() > 500) book.intro = book.intro.substring(0, 500) + "…";
        book.blurb = book.intro;
        book.tags = splitTags(extractText(node, opt(fields, "kind"), source.engine));
        String rawBookUrl = extractText(node, opt(fields, "bookUrl"), source.engine);
        if (rawBookUrl.isEmpty()) rawBookUrl = extractText(node, opt(fields, "url"), source.engine);
        book.bookUrl = absolute(rawBookUrl, pageUrl);
        if (book.bookUrl.isEmpty()) return null;
        book.key = "web:" + source.id + ":" + book.bookUrl;
        book.id = book.bookUrl;
        String cover = extractText(node, opt(fields, "cover"), source.engine);
        if (cover.isEmpty() && node instanceof Html.Node) {
            Html.Node htmlNode = (Html.Node) node;
            Html.Node image = Html.selectFirst(htmlNode, "img");
            if (image != null) cover = image.attr("src").isEmpty() ? image.attr("data-src") : image.attr("src");
        }
        book.coverUrl = absolute(cover, pageUrl);
        book.quote = "";
        book.category = book.tags.isEmpty() ? "" : book.tags.get(0);
        return book;
    }

    private static Book copyCandidate(Book candidate, Source source) {
        Book book = new Book();
        book.key = candidate.key;
        book.id = candidate.id;
        book.title = candidate.title;
        book.author = candidate.author;
        book.intro = candidate.intro;
        book.blurb = candidate.blurb;
        book.tags = new ArrayList<>(candidate.tags);
        book.category = candidate.category;
        book.bookUrl = candidate.bookUrl;
        book.sourceId = source.id;
        book.sourceName = source.name;
        book.local = false;
        return book;
    }

    // ---------------------------------------------------------------------
    // Parsing helpers
    // ---------------------------------------------------------------------

    private static final class Response {
        final String text;
        final String url;
        Response(String text, String url) {
            this.text = text;
            this.url = url;
        }
    }

    public static ImportResult importSourcesUrl(String url) throws SourceException {
        String normalized = SourceLinks.resolve(url, "");
        ImportResult result = importSources(fetch(normalized, null, null).text);
        for (Source source : result.sources) source.importUrl = normalized;
        return result;
    }

    public static final class CatalogEntry {
        public String name, url, version, description;
    }

    public static List<CatalogEntry> loadCatalog(String url) throws SourceException {
        String normalized = SourceLinks.resolve(url, "");
        Response response = fetch(normalized, null, null);
        return parseCatalog(response.text, response.url);
    }

    static List<CatalogEntry> parseCatalog(String text, String base) throws SourceException {
        try {
            JSONArray array = new JSONArray(text.trim().replace("\uFEFF", ""));
            if (array.length() > 500) throw new SourceException("书源列表最多支持 500 项。");
            List<CatalogEntry> entries = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                CatalogEntry entry = new CatalogEntry();
                entry.name = item.optString("name", "").trim();
                String link = item.optString("url", "").trim();
                if (link.isEmpty()) link = item.optString("filename", "").trim();
                if (entry.name.isEmpty() || link.isEmpty())
                    throw new SourceException("列表第 " + (i + 1) + " 项缺少 name 或 url / filename。");
                entry.url = SourceLinks.resolve(link, base);
                entry.version = item.optString("version", "");
                entry.description = item.optString("description", "");
                entries.add(entry);
            }
            return entries;
        } catch (SourceException error) { throw error;
        } catch (Exception error) {
            throw new SourceException("书源列表应为 JSON 数组，每项包含 name 和 url 或 filename。", error);
        }
    }

    private static Response fetch(String url, JSONObject headers, Source source) throws SourceException {
        String target = url == null ? "" : url.trim();
        if (target.isEmpty()) throw new SourceException("书源返回了空地址。");
        if (!target.startsWith("http://") && !target.startsWith("https://")) {
            throw new SourceException("不支持的地址：" + target);
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(target).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(18000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) ShiyueReader/2.0");
            connection.setRequestProperty("Accept", "text/html,application/json;q=0.9,*/*;q=0.8");
            connection.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (headers != null) {
                Iterator<String> keys = headers.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    String value = headers.optString(key, "");
                    String lower = key.toLowerCase(Locale.ROOT);
                    if (lower.equals("host") || lower.equals("content-length")) continue;
                    try {
                        connection.setRequestProperty(key, value);
                    } catch (Exception ignored) {
                    }
                }
            }
            int status = connection.getResponseCode();
            if (status >= 400) throw new SourceException("请求失败（HTTP " + status + "）。");
            String contentType = connection.getContentType();
            String charsetName = "UTF-8";
            if (contentType != null) {
                Matcher matcher = Pattern.compile("charset=([^;]+)", Pattern.CASE_INSENSITIVE).matcher(contentType);
                if (matcher.find()) charsetName = matcher.group(1).trim().replace("\"", "").replace("'", "");
            }
            byte[] bytes = readLimited(connection.getInputStream());
            String text = decode(bytes, charsetName);
            if (text.length() > 100 && text.contains("charset=")) {
                Matcher meta = Pattern.compile("(?i)<meta[^>]+charset=[\"']?([a-zA-Z0-9_-]+)").matcher(text.substring(0, Math.min(2048, text.length())));
                if (meta.find()) {
                    String declared = meta.group(1);
                    if (!declared.equalsIgnoreCase(charsetName)) {
                        String retry = decode(bytes, declared);
                        if (!retry.isEmpty()) text = retry;
                    }
                }
            }
            String finalUrl = connection.getURL().toString();
            return new Response(text, finalUrl);
        } catch (SourceException error) {
            throw error;
        } catch (Exception error) {
            throw new SourceException("网络没连上。稍后再试，或先读书架里的离线书。", error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static byte[] readLimited(InputStream stream) throws IOException {
        if (stream == null) return new byte[0];
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        int total = 0;
        while ((read = stream.read(buffer)) >= 0) {
            total += read;
            if (total > MAX_BODY) throw new IOException("响应过大");
            output.write(buffer, 0, read);
        }
        stream.close();
        return output.toByteArray();
    }

    private static String decode(byte[] bytes, String charsetName) {
        try {
            String normalized = charsetName.toLowerCase(Locale.ROOT);
            if (normalized.equals("gb2312") || normalized.equals("gbk") || normalized.equals("gb18030")) {
                normalized = "GBK";
            }
            Charset charset = Charset.forName(normalized);
            String text = new String(bytes, charset);
            if (text.contains("\uFFFD") && !normalized.equals("UTF-8")) {
                return new String(bytes, StandardCharsets.UTF_8);
            }
            return text;
        } catch (Exception error) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private static Object parseBody(Source source, String text) throws SourceException {
        if ("json".equals(source.engine)) {
            try {
                String trimmed = text.trim();
                if (trimmed.startsWith("[")) return new JSONArray(trimmed);
                return new JSONObject(trimmed);
            } catch (Exception error) {
                throw new SourceException("JSON 接口返回的内容无法解析。", error);
            }
        }
        return Html.parse(text);
    }

    private static Object getPath(Object root, String path) {
        String expr = path == null ? "" : path.trim();
        if (expr.startsWith("@json:")) expr = expr.substring(6);
        if (expr.startsWith("$.")) expr = expr.substring(2);
        else if (expr.startsWith("$")) expr = expr.substring(1);
        expr = expr.replaceAll("\\[\\*\\]", "").replaceAll("\\[(['\"])(.*?)\\1\\]", ".$2")
                .replaceAll("\\[(\\d+)\\]", ".$1");
        String[] parts = expr.split("\\.");
        Object current = root;
        for (String part : parts) {
            if (part.isEmpty() || "*".equals(part)) continue;
            if (current == null) return null;
            if (current instanceof JSONObject) {
                if (part.equals("length") || part.equals("size")) return ((JSONObject) current).length();
                current = ((JSONObject) current).opt(part);
            } else if (current instanceof JSONArray) {
                try {
                    current = ((JSONArray) current).opt(Integer.parseInt(part));
                } catch (Exception error) {
                    return null;
                }
            } else {
                return null;
            }
        }
        return current;
    }

    private static List<Object> listNodes(Object root, String rule, String engine) throws SourceException {
        List<Object> nodes = new ArrayList<>();
        if (rule == null || rule.trim().isEmpty()) return nodes;
        String listRule = rule.split("##")[0].split("\\|\\|")[0].trim();
        if ("json".equals(engine)) {
            Object value = getPath(root, listRule);
            if (value instanceof JSONArray) {
                JSONArray array = (JSONArray) value;
                for (int i = 0; i < array.length(); i++) nodes.add(array.opt(i));
            } else if (value instanceof JSONObject) {
                JSONObject object = (JSONObject) value;
                Iterator<String> keys = object.keys();
                while (keys.hasNext()) {
                    Object item = object.opt(keys.next());
                    if (item instanceof JSONObject) nodes.add(item);
                }
            }
            return nodes;
        }
        if (!(root instanceof Html.Node)) return nodes;
        for (Html.Node node : Html.select((Html.Node) root, listRule)) nodes.add(node);
        return nodes;
    }

    private static String extractText(Object root, String rule, String engine) throws SourceException {
        if (rule == null) return "";
        String value = rule.trim();
        if (value.isEmpty()) return "";
        if (value.startsWith("@js:") || value.startsWith("<js>")) return "";
        if (value.contains("||")) {
            for (String item : value.split("\\|\\|")) {
                String result = extractText(root, item, engine);
                if (result != null && !result.trim().isEmpty()) return result;
            }
            return "";
        }
        String selector = value;
        String replacementRegex = null;
        String replacement = "";
        String[] replacementParts = value.split("##", 3);
        if (replacementParts.length >= 3) {
            selector = replacementParts[0];
            replacementRegex = replacementParts[1];
            replacement = replacementParts[2].replace("\\n", "\n");
        }
        String result;
        if ("json".equals(engine)) {
            Object found = getPath(root, selector);
            if (found == null) result = "";
            else if (found instanceof JSONArray) {
                JSONArray array = (JSONArray) found;
                StringBuilder builder = new StringBuilder();
                for (int i = 0; i < array.length(); i++) {
                    if (builder.length() > 0) builder.append("，");
                    builder.append(String.valueOf(array.opt(i)));
                }
                result = builder.toString();
            } else if (found instanceof JSONObject) {
                JSONObject object = (JSONObject) found;
                result = object.optString("name", object.optString("title", object.optString("text", "")));
            } else {
                result = String.valueOf(found);
            }
        } else {
            Html.Node node = null;
            if (root instanceof Html.Node) node = (Html.Node) root;
            if (node == null) return "";
            String attr = "text";
            String select = selector.trim();
            Matcher matcher = Pattern.compile("^(.*?)\\s*@([a-zA-Z:_-]+)$", Pattern.DOTALL).matcher(select);
            if (matcher.matches()) {
                select = matcher.group(1).trim();
                attr = matcher.group(2).toLowerCase(Locale.ROOT);
            }
            Html.Node target;
            if (select.isEmpty() || "@".equals(select)) target = node;
            else target = Html.selectFirst(node, select);
            if (target == null) return "";
            if ("text".equals(attr) || "owntext".equals(attr)) result = Html.innerText(target);
            else if ("html".equals(attr) || "innerhtml".equals(attr)) result = Html.innerText(target);
            else result = target.attr(attr);
        }
        if (replacementRegex != null) {
            try {
                result = result.replaceAll(replacementRegex, replacement);
            } catch (Exception ignored) {
            }
        }
        return result;
    }

    private static String opt(JSONObject object, String key) {
        return object == null ? "" : object.optString(key, "");
    }

    private static JSONObject baseVars(Source source) {
        JSONObject vars = new JSONObject();
        try {
            putQuiet(vars, "baseUrl", source.baseUrl == null ? "" : source.baseUrl);
            putQuiet(vars, "keyword", "");
            putQuiet(vars, "page", "1");
            putQuiet(vars, "bookUrl", "");
            putQuiet(vars, "tocUrl", "");
            putQuiet(vars, "chapterUrl", "");
            putQuiet(vars, "chapterTitle", "");
        } catch (Exception ignored) {
        }
        return vars;
    }

    private static String interpolate(String template, JSONObject vars) throws SourceException {
        if (template == null) return "";
        String result = template;
        Pattern pattern = Pattern.compile("\\{\\{\\s*([\\w.-]+)\\s*\\}\\}");
        Matcher matcher = pattern.matcher(template);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = vars.optString(key, matcher.group(0));
            if ("keyword".equals(key)) {
                try {
                    value = URLEncoder.encode(value, "UTF-8").replace("+", "%20");
                } catch (Exception ignored) {
                }
            }
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(buffer);
        result = buffer.toString();
        return absolute(result, vars.optString("baseUrl", ""));
    }

    private static JSONObject headers(Source source) {
        return source.config.optJSONObject("headers");
    }

    private static String absolute(String raw, String base) {
        if (raw == null) return "";
        String value = raw.trim();
        if (value.isEmpty()) return "";
        if (value.startsWith("data:") || value.startsWith("javascript:") || value.startsWith("blob:")) return "";
        try {
            URI uri = URI.create(value);
            if (uri.isAbsolute()) return uri.toString();
            URI baseUri = URI.create(base);
            return baseUri.resolve(value).toString();
        } catch (Exception error) {
            return value;
        }
    }

    private static String cleanTitle(String value, String fallback) {
        String text = cleanSpace(value).replaceAll("^《", "").replaceAll("》$", "")
                .replaceAll("\\s*最新章节.*$", "");
        if (text.length() > 120) text = text.substring(0, 120);
        return text.isEmpty() ? fallback : text;
    }

    private static String cleanSpace(String value) {
        if (value == null) return "";
        return value.replace('\u00A0', ' ').replaceAll("[ \\t\\n\\r]+", " ").trim();
    }

    private static List<String> splitTags(String value) {
        List<String> tags = new ArrayList<>();
        if (value == null) return tags;
        for (String part : value.split("[,，/|、\\s]+")) {
            String tag = part.trim();
            if (!tag.isEmpty() && tags.size() < 8) tags.add(tag);
        }
        return tags;
    }

    private static String slug(String name) {
        String base = name == null ? "source" : name.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\u4e00-\\u9fa5]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) base = "source";
        return base.length() > 32 ? base.substring(0, 32) : base;
    }
}
