package com.shiyue.reader;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;

public class SourceImportTest {
    interface Action { void run() throws Exception; }
    static void check(boolean value, String reason) { if (!value) throw new AssertionError(reason); }
    static void rejects(Action action) throws Exception {
        try { action.run(); } catch (SourceEngine.SourceException expected) { return; }
        throw new AssertionError("Expected invalid input rejection");
    }
    public static void main(String[] args) throws Exception {
        String config = Files.readString(Paths.get(args[0]));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/repo/index.json", exchange -> {
            byte[] data = "[{\"name\":\"Test\",\"filename\":\"source.json\",\"version\":\"1.0\"}]".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            try (java.io.OutputStream out = exchange.getResponseBody()) { out.write(data); }
        });
        server.createContext("/repo/source.json", exchange -> {
            byte[] data = config.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            try (java.io.OutputStream out = exchange.getResponseBody()) { out.write(data); }
        });
        server.createContext("/bad", exchange -> {
            exchange.sendResponseHeaders(503, -1); exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            List<SourceEngine.CatalogEntry> list = SourceEngine.loadCatalog(base + "/repo/index.json");
            check(list.size() == 1, "catalog count");
            check(list.get(0).url.equals(base + "/repo/source.json"), "relative path");
            Source imported = SourceEngine.importSourcesUrl(list.get(0).url).sources.get(0);
            check(imported.importUrl.equals(list.get(0).url), "download origin");
            check(Source.fromJson(imported.toJson()).importUrl.equals(imported.importUrl), "persisted origin");
            check(SourceLinks.resolve("https://github.com/u/r/blob/main/a.json", "").equals(
                    "https://raw.githubusercontent.com/u/r/main/a.json"), "GitHub raw URL");
            check(SourceEngine.parseCatalog("[]", base).isEmpty(), "empty list");
            rejects(() -> SourceLinks.resolve("file:///tmp/source", ""));
            rejects(() -> SourceLinks.resolve("https://user:pass@example.com/a", ""));
            rejects(() -> SourceEngine.parseCatalog("[{\"name\":\"missing URL\"}]", base));
            rejects(() -> SourceEngine.importSources("class Demo extends ComicSource {}"));
            rejects(() -> SourceEngine.importSourcesUrl(base + "/bad"));
            System.out.println("PASS: catalog, relative URL, HTTP import, persistence, GitHub URL, invalid configs, HTTP failure");
        } finally { server.stop(0); }
    }
}
