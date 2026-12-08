package com.shiyue.reader;

import java.net.URI;

/** Resolve repository entries without treating webpage HTML as source configuration. */
final class SourceLinks {
    static String resolve(String raw, String base) throws SourceEngine.SourceException {
        try {
            String value = raw == null ? "" : raw.trim();
            if (value.isEmpty()) throw new IllegalArgumentException();
            URI uri = URI.create(value);
            if (!uri.isAbsolute()) {
                if (base == null || base.isEmpty()) throw new IllegalArgumentException();
                uri = URI.create(base).resolve(uri);
            }
            String scheme = uri.getScheme();
            if (!("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                    || uri.getHost() == null || uri.getRawUserInfo() != null) throw new IllegalArgumentException();
            if ("github.com".equalsIgnoreCase(uri.getHost())) {
                String[] parts = uri.getRawPath().split("/", 5);
                if (parts.length == 5 && "blob".equals(parts[3]))
                    return "https://raw.githubusercontent.com/" + parts[1] + "/" + parts[2] + "/" + parts[4];
            }
            return uri.toASCIIString();
        } catch (Exception error) {
            throw new SourceEngine.SourceException("请输入完整的 HTTP / HTTPS 配置链接。", error);
        }
    }
}
