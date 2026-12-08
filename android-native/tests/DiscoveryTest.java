package com.shiyue.reader;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.json.*;

public class DiscoveryTest {
    static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/rank", e -> {
            boolean second = "page=2".equals(e.getRequestURI().getQuery());
            String text = second ? "<html></html>" : "<article><a href='/book/1'>First</a><span>Author</span></article><article><a href='/book/1'>Duplicate</a></article>";
            if (!"test".equals(e.getRequestHeaders().getFirst("X-Test"))) { e.sendResponseHeaders(403, -1); e.close(); return; }
            byte[] data = text.getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200, data.length); e.getResponseBody().write(data); e.close();
        });
        server.createContext("/json", e -> {
            byte[] data = "{\"items\":[{\"name\":\"JSON Book\",\"url\":\"/book/2\"}]}".getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200, data.length); e.getResponseBody().write(data); e.close();
        });
        server.createContext("/fail", e -> { e.sendResponseHeaders(503, -1); e.close(); });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            Source s = new Source(); s.id = "test"; s.name = "Test"; s.baseUrl = base;
            s.config.put("headers", new JSONObject().put("X-Test", "test"));
            JSONObject section = new JSONObject().put("title", "Hot").put("url", "/rank?page={{page}}")
                .put("list", "article").put("fields", new JSONObject().put("name", "a@text").put("bookUrl", "a@href").put("author", "span@text"));
            s.config.put("explore", new JSONArray().put(section));
            check(SourceEngine.exploreSections(Source.fromJson(s.toJson())).size() == 1, "section persistence");
            SourceEngine.SearchResult first = SourceEngine.explore(s, section, 1);
            check(first.books.size() == 1, "duplicate removal");
            check(first.books.get(0).bookUrl.equals(base + "/book/1"), "relative book URL");
            check(first.books.get(0).sourceId.equals("test"), "source identity");
            check(SourceEngine.explore(s, section, 2).books.isEmpty(), "page substitution and empty page");
            s.engine = "json";
            JSONObject json = new JSONObject().put("url", "/json").put("list", "items")
                .put("fields", new JSONObject().put("name", "name").put("bookUrl", "url"));
            check(SourceEngine.explore(s, json, 1).books.get(0).title.equals("JSON Book"), "JSON result parsing");
            boolean failed = false;
            try { SourceEngine.explore(s, new JSONObject(), 1); } catch (SourceEngine.SourceException expected) { failed = true; }
            check(failed, "incomplete rule rejection");
            json.put("url", "/fail"); failed = false;
            try { SourceEngine.explore(s, json, 1); } catch (SourceEngine.SourceException expected) { failed = true; }
            check(failed, "HTTP failure surfaced");
            JSONObject legacy = new JSONObject().put("bookSourceName", "Legacy").put("bookSourceUrl", base)
                .put("exploreUrl", "Hot::/rank?page={{page}}&&Recommended::/rank")
                .put("ruleExplore", new JSONObject().put("bookList", "article").put("name", "a@text").put("bookUrl", "a@href"));
            check(SourceEngine.exploreSections(SourceEngine.normalize(legacy)).size() == 2, "Legado static categories");
            legacy.put("exploreUrl", "[{\"title\":\"Hot\",\"url\":\"/rank\"}]");
            check(SourceEngine.exploreSections(SourceEngine.normalize(legacy)).size() == 1, "Legado JSON categories");
            legacy.put("exploreUrl", "@js:evil()");
            check(SourceEngine.exploreSections(SourceEngine.normalize(legacy)).isEmpty(), "dynamic discovery ignored");
            check(SourceEngine.exploreSections(new Source()).isEmpty(), "unsupported source empty state");
            System.out.println("PASS: HTML/JSON discovery, headers, pagination, deduplication, source identity, persistence, invalid rules, HTTP errors, Legado categories");
        } finally { server.stop(0); }
    }
}