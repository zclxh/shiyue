package com.shiyue.reader;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Imports a local TXT or EPUB into the app's private library.
 * This parser is deliberately offline: no remote assets, scripts or styles are loaded.
 */
public final class Importer {
    private static final int MAX_FILE_BYTES = 40 * 1024 * 1024;
    private static final int MAX_UNZIPPED_BYTES = 70 * 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 12 * 1024 * 1024;

    private static final Pattern TXT_HEADING = Pattern.compile(
            "^(第\\s*[0-9零〇一二三四五六七八九十百千万两]+\\s*[章节回卷部篇集]"
                    + "|序章|楔子|引子|前言|序言|后记|尾声|终章|番外|正文"
                    + "|chapter\\s+\\d+)([\\s　:：、.．·—\\-（(].{0,42})?$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern ROOTFILE = Pattern.compile(
            "full-path\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);

    private Importer() {
    }

    public static Book parse(String fileName, byte[] data) throws Exception {
        if (data == null || data.length == 0) throw new Exception("文件是空的。");
        if (data.length > MAX_FILE_BYTES) throw new Exception("文件太大了，最大支持 40 MB。");
        String name = fileName == null ? "" : fileName.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        boolean epub = lower.endsWith(".epub") || isZip(data);
        if (epub) return parseEpub(data, name);
        if (lower.endsWith(".pdf") || lower.endsWith(".mobi") || lower.endsWith(".azw")
                || lower.endsWith(".azw3")) {
            throw new Exception("暂不支持这个格式。请选择 TXT 或 EPUB。");
        }
        return parseTxt(data, name);
    }

    private static boolean isZip(byte[] data) {
        return data.length > 4 && data[0] == 'P' && data[1] == 'K'
                && (data[2] == 3 || data[2] == 5 || data[2] == 7);
    }

    // ---------------------------------------------------------------- TXT

    private static Book parseTxt(byte[] data, String fileName) throws Exception {
        String text = decodeText(data);
        text = text.replace("\r\n", "\n").replace('\r', '\n')
                .replace("\u0000", "").replace("\uFEFF", "");
        if (text.trim().isEmpty()) throw new Exception("这个 TXT 里没有可读的文字。");

        String[] lines = text.split("\n", -1);
        List<Chapter> chapters = new ArrayList<>();
        List<String> paragraphs = new ArrayList<>();
        String currentTitle = null;
        String prefaceTitle = "开始";
        boolean anyHeading = false;

        for (String line : lines) {
            String trimmed = line.trim();
            if (isTxtHeading(trimmed)) {
                anyHeading = true;
                if (!paragraphs.isEmpty()) {
                    chapters.add(txtChapter(currentTitle == null ? prefaceTitle : currentTitle,
                            paragraphs, chapters.size()));
                    paragraphs = new ArrayList<>();
                }
                currentTitle = trimmed.replaceAll("\\s+", " ").trim();
            } else if (!trimmed.isEmpty()) {
                paragraphs.add(trimmed.replaceAll("[ \\t\\u00A0]+", " "));
            }
        }
        if (!paragraphs.isEmpty()) {
            chapters.add(txtChapter(currentTitle == null ? "全文" : currentTitle,
                    paragraphs, chapters.size()));
        }
        if (chapters.isEmpty()) {
            String single = normalizeTxtParagraphs(text);
            if (single.isEmpty()) throw new Exception("这个 TXT 里没有可读的文字。");
            Chapter chapter = new Chapter();
            chapter.title = anyHeading ? "正文" : "全文";
            chapter.content = single;
            chapter.index = 0;
            chapters.add(chapter);
        }
        if (chapters.size() > 2000) chapters = new ArrayList<>(chapters.subList(0, 2000));

        Book book = new Book();
        String base = stripExtension(fileName);
        if (base == null || base.trim().isEmpty()) base = "未命名";
        String[] titleAuthor = splitTitleAuthor(base);
        book.id = "local-" + System.currentTimeMillis();
        book.key = "";
        book.title = titleAuthor[0];
        book.author = titleAuthor[1];
        book.category = "本地";
        book.era = "TXT";
        book.intro = "从本地 TXT 导入，共 " + chapters.size() + " 章。";
        book.blurb = "本地 TXT 文件";
        book.tags.add("本地导入");
        book.tags.add("TXT");
        book.chapters = chapters;
        return book;
    }

    private static Chapter txtChapter(String title, List<String> paragraphs, int index) {
        Chapter chapter = new Chapter();
        chapter.title = title;
        chapter.index = index;
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < paragraphs.size(); i++) {
            if (i > 0) builder.append("\n\n");
            builder.append(paragraphs.get(i));
        }
        chapter.content = builder.toString();
        return chapter;
    }

    private static boolean isTxtHeading(String line) {
        if (line == null || line.isEmpty() || line.length() > 64) return false;
        return TXT_HEADING.matcher(line).matches();
    }

    private static String normalizeTxtParagraphs(String text) {
        StringBuilder builder = new StringBuilder();
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean hasText = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            if (hasText) builder.append("\n\n");
            builder.append(trimmed.replaceAll("[ \\t\\u00A0]+", " "));
            hasText = true;
        }
        return builder.toString();
    }

    private static String[] splitTitleAuthor(String base) {
        String title = base.trim();
        String author = "未知作者";
        Matcher bookMark = Pattern.compile("《(.+?)》\\s*(.*)").matcher(title);
        if (bookMark.matches()) {
            title = bookMark.group(1).trim();
            if (!bookMark.group(2).trim().isEmpty()) author = bookMark.group(2).trim();
            return new String[]{title, author};
        }
        Matcher sep = Pattern.compile("^(.+?)\\s*[-_—–·]\\s*(.+)$").matcher(title);
        if (sep.matches()) {
            String possibleTitle = sep.group(1).trim();
            String possibleAuthor = sep.group(2).trim();
            if (!possibleTitle.isEmpty() && !possibleAuthor.isEmpty()
                    && possibleTitle.length() >= 1 && possibleAuthor.length() <= 30) {
                title = possibleTitle;
                author = possibleAuthor;
            }
        }
        return new String[]{title, author};
    }

    private static String stripExtension(String fileName) {
        if (fileName == null) return null;
        String base = fileName;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) base = base.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);
        return base;
    }

    private static String decodeText(byte[] data) {
        if (data.length >= 3 && data[0] == (byte) 0xEF && data[1] == (byte) 0xBB && data[2] == (byte) 0xBF) {
            return new String(data, 3, data.length - 3, StandardCharsets.UTF_8);
        }
        if (data.length >= 2 && data[0] == (byte) 0xFF && data[1] == (byte) 0xFE) {
            return new String(data, 2, data.length - 2, StandardCharsets.UTF_16LE);
        }
        if (data.length >= 2 && data[0] == (byte) 0xFE && data[1] == (byte) 0xFF) {
            return new String(data, 2, data.length - 2, StandardCharsets.UTF_16BE);
        }
        try {
            return decodeStrict(data, StandardCharsets.UTF_8);
        } catch (CharacterCodingException ignored) {
            try {
                return decodeStrict(data, Charset.forName("GB18030"));
            } catch (Exception ignoredAgain) {
                return new String(data, Charset.forName("GB18030"));
            }
        }
    }

    private static String decodeStrict(byte[] data, Charset charset) throws CharacterCodingException {
        return charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(data)).toString();
    }

    // ---------------------------------------------------------------- EPUB

    private static Book parseEpub(byte[] data, String fileName) throws Exception {
        Map<String, byte[]> entries = unzip(data);
        String opfPath = null;
        byte[] container = findEntry(entries, "META-INF/container.xml");
        if (container != null) {
            Matcher matcher = ROOTFILE.matcher(new String(container, StandardCharsets.UTF_8));
            if (matcher.find()) opfPath = matcher.group(1);
        }
        if (opfPath == null) {
            for (String path : entries.keySet()) {
                if (path.toLowerCase(Locale.ROOT).endsWith(".opf")) {
                    opfPath = path;
                    break;
                }
            }
        }
        if (opfPath == null) throw new Exception("EPUB 里找不到书的内容清单。");
        byte[] opf = findEntry(entries, opfPath);
        if (opf == null) throw new Exception("EPUB 的内容清单无法读取。");

        Opf parsed = parseOpf(opf);
        String opfDir = directoryOf(normalizePath(opfPath));
        List<Chapter> chapters = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        int index = 0;
        for (String idref : parsed.spine) {
            OpfItem item = parsed.manifest.get(idref);
            if (item == null || !isHtml(item.mediaType, item.href)) continue;
            String href = item.href;
            String lower = href.toLowerCase(Locale.ROOT);
            if (lower.contains("nav") || lower.contains("toc")) continue;
            String path = resolvePath(opfDir, href);
            byte[] html = findEntry(entries, path);
            if (html == null) continue;
            String raw = new String(html, StandardCharsets.UTF_8).replace("\uFEFF", "");
            Html.Node doc = Html.parse(raw);
            String bodyText = extractEpubText(doc);
            if (bodyText.length() < 24) continue;
            String title = extractEpubTitle(doc);
            bodyText = stripDuplicateHeading(bodyText, title);
            if (bodyText.length() < 24) continue;
            if (title.isEmpty()) title = "第 " + (index + 1) + " 章";
            String fingerprint = bodyText.length() + ":" + bodyText.substring(0, Math.min(80, bodyText.length()));
            if (seen.contains(fingerprint)) continue;
            seen.add(fingerprint);
            Chapter chapter = new Chapter();
            chapter.title = trimTitle(title);
            chapter.content = bodyText;
            chapter.index = index++;
            chapters.add(chapter);
        }
        if (chapters.isEmpty()) {
            List<String> paths = new ArrayList<>();
            for (String path : entries.keySet()) {
                String lower = path.toLowerCase(Locale.ROOT);
                if ((lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))
                        && !lower.contains("nav") && !lower.contains("toc")) {
                    paths.add(path);
                }
            }
            Collections.sort(paths);
            for (String path : paths) {
                byte[] html = entries.get(path);
                if (html == null) continue;
                Html.Node doc = Html.parse(new String(html, StandardCharsets.UTF_8));
                String bodyText = extractEpubText(doc);
                if (bodyText.length() < 24) continue;
                String title = extractEpubTitle(doc);
                bodyText = stripDuplicateHeading(bodyText, title);
                if (bodyText.length() < 24) continue;
                Chapter chapter = new Chapter();
                chapter.title = title.isEmpty() ? "第 " + (index + 1) + " 章" : trimTitle(title);
                chapter.content = bodyText;
                chapter.index = index++;
                chapters.add(chapter);
            }
        }
        if (chapters.isEmpty()) throw new Exception("EPUB 里没有找到正文。");
        if (chapters.size() > 2000) chapters = new ArrayList<>(chapters.subList(0, 2000));

        Book book = new Book();
        String base = stripExtension(fileName);
        book.id = "local-" + System.currentTimeMillis();
        book.key = "";
        book.title = parsed.title == null || parsed.title.trim().isEmpty()
                ? (base == null || base.trim().isEmpty() ? "未命名" : base)
                : parsed.title.trim();
        book.author = parsed.creator == null || parsed.creator.trim().isEmpty()
                ? "未知作者" : parsed.creator.trim();
        book.category = "本地";
        book.era = "EPUB";
        book.intro = "从本地 EPUB 导入，共 " + chapters.size() + " 章。";
        book.blurb = "本地 EPUB 文件";
        book.tags.add("本地导入");
        book.tags.add("EPUB");
        book.chapters = chapters;
        return book;
    }

    private static Map<String, byte[]> unzip(byte[] data) throws Exception {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data));
        int total = 0;
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }
                String name = normalizePath(entry.getName());
                String lower = name.toLowerCase(Locale.ROOT);
                boolean useful = lower.endsWith(".opf") || lower.endsWith(".xml")
                        || lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm");
                if (!useful) {
                    zip.closeEntry();
                    continue;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                int entryTotal = 0;
                while ((read = zip.read(buffer)) >= 0) {
                    entryTotal += read;
                    total += read;
                    if (entryTotal > MAX_ENTRY_BYTES) throw new Exception("EPUB 里的单个文件太大。");
                    if (total > MAX_UNZIPPED_BYTES) throw new Exception("EPUB 解压后太大了。");
                    out.write(buffer, 0, read);
                }
                entries.put(name, out.toByteArray());
                zip.closeEntry();
            }
        } catch (IOException error) {
            throw new Exception("EPUB 文件损坏或无法解压。");
        } finally {
            try {
                zip.close();
            } catch (IOException ignored) {
            }
        }
        return entries;
    }

    private static Opf parseOpf(byte[] data) throws Exception {
        Opf result = new Opf();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            parser.setInput(new ByteArrayInputStream(data), null);
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String tag = localName(parser.getName());
                    if ("title".equals(tag) && result.title == null) {
                        result.title = readText(parser);
                    } else if ("creator".equals(tag) && result.creator == null) {
                        result.creator = readText(parser);
                    } else if ("item".equals(tag)) {
                        String id = attr(parser, "id");
                        String href = attr(parser, "href");
                        String media = attr(parser, "media-type");
                        if (!id.isEmpty() && !href.isEmpty()) {
                            result.manifest.put(id, new OpfItem(href, media));
                        }
                    } else if ("itemref".equals(tag)) {
                        String idref = attr(parser, "idref");
                        if (!idref.isEmpty()) result.spine.add(idref);
                    }
                }
                event = parser.next();
            }
        } catch (Exception error) {
            throw new Exception("EPUB 的内容清单格式不正确。");
        }
        return result;
    }

    private static String readText(XmlPullParser parser) throws Exception {
        String text = parser.nextText();
        return text == null ? "" : text.trim();
    }

    private static String attr(XmlPullParser parser, String name) {
        for (int i = 0; i < parser.getAttributeCount(); i++) {
            if (name.equals(localName(parser.getAttributeName(i)))) {
                String value = parser.getAttributeValue(i);
                return value == null ? "" : value;
            }
        }
        return "";
    }

    private static String localName(String value) {
        if (value == null) return "";
        int colon = value.indexOf(':');
        return colon >= 0 ? value.substring(colon + 1) : value;
    }

    private static boolean isHtml(String mediaType, String href) {
        String media = mediaType == null ? "" : mediaType.toLowerCase(Locale.ROOT);
        String lower = href == null ? "" : href.toLowerCase(Locale.ROOT);
        return media.contains("html") || media.contains("xhtml")
                || lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm");
    }

    private static String extractEpubText(Html.Node doc) {
        Html.Node body = Html.selectFirst(doc, "body");
        String text = Html.textPreserveBlocks(body == null ? doc : body);
        return text.replace("\u00A0", " ").replace("\uFEFF", "").trim();
    }

    private static String extractEpubTitle(Html.Node doc) {
        Html.Node first = Html.selectFirst(doc, "h1");
        if (first == null) first = Html.selectFirst(doc, "h2");
        String title = first == null ? "" : Html.text(first);
        if (title.trim().isEmpty()) {
            Html.Node titleTag = Html.selectFirst(doc, "title");
            if (titleTag != null) title = Html.text(titleTag);
        }
        return title == null ? "" : title.replaceAll("\\s+", " ").trim();
    }

    /** EPUB often repeats the chapter heading as the first body line; the reader already draws it. */
    private static String stripDuplicateHeading(String bodyText, String title) {
        String cleanTitle = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (cleanTitle.isEmpty() || bodyText == null || bodyText.isEmpty()) return bodyText;
        int newline = bodyText.indexOf('\n');
        String firstLine = (newline < 0 ? bodyText : bodyText.substring(0, newline))
                .replaceAll("\\s+", " ").trim();
        if (!firstLine.equals(cleanTitle)) return bodyText;
        return newline < 0 ? "" : bodyText.substring(newline + 1).trim();
    }

    private static String trimTitle(String title) {
        String clean = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (clean.length() > 80) clean = clean.substring(0, 80);
        return clean.isEmpty() ? "未命名章节" : clean;
    }

    private static byte[] findEntry(Map<String, byte[]> entries, String rawPath) {
        String path = normalizePath(rawPath);
        byte[] bytes = entries.get(path);
        if (bytes != null) return bytes;
        try {
            String decoded = java.net.URLDecoder.decode(path, "UTF-8");
            bytes = entries.get(decoded);
            if (bytes != null) return bytes;
        } catch (Exception ignored) {
        }
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(path)) return entry.getValue();
        }
        return null;
    }

    private static String normalizePath(String path) {
        if (path == null) return "";
        String clean = path.replace('\\', '/').trim();
        while (clean.startsWith("./")) clean = clean.substring(2);
        while (clean.startsWith("/")) clean = clean.substring(1);
        return clean;
    }

    private static String directoryOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash + 1);
    }

    private static String resolvePath(String baseDir, String href) {
        String clean = href == null ? "" : href.trim().replace('\\', '/');
        int hash = clean.indexOf('#');
        if (hash >= 0) clean = clean.substring(0, hash);
        int query = clean.indexOf('?');
        if (query >= 0) clean = clean.substring(0, query);
        String combined = baseDir + (clean.startsWith("/") ? clean.substring(1) : clean);
        String[] parts = combined.split("/");
        List<String> stack = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (!stack.isEmpty()) stack.remove(stack.size() - 1);
            } else {
                stack.add(part);
            }
        }
        return String.join("/", stack);
    }

    private static final class OpfItem {
        final String href;
        final String mediaType;

        OpfItem(String href, String mediaType) {
            this.href = href;
            this.mediaType = mediaType;
        }
    }

    private static final class Opf {
        String title;
        String creator;
        final Map<String, OpfItem> manifest = new LinkedHashMap<>();
        final List<String> spine = new ArrayList<>();
    }
}
