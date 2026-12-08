package com.shiyue.reader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** A user-supplied rule set. The original normalized JSON is preserved and re-read by SourceEngine. */
public final class Source {
    public String id;
    public String name;
    public String icon;
    public String description = "";
    public String baseUrl = "";
    public String importUrl = "";
    public String engine = "html";
    public boolean enabled = true;
    public boolean legacy = false;
    public JSONObject config = new JSONObject();
    public List<String> warnings = new ArrayList<>();

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("id", id);
            json.put("name", name);
            json.put("icon", icon);
            json.put("description", description);
            json.put("baseUrl", baseUrl);
            json.put("importUrl", importUrl);
            json.put("engine", engine);
            json.put("enabled", enabled);
            json.put("legacy", legacy);
            json.put("config", config);
            JSONArray warningArray = new JSONArray();
            for (String warning : warnings) warningArray.put(warning);
            json.put("warnings", warningArray);
        } catch (Exception ignored) {
        }
        return json;
    }

    public static Source fromJson(JSONObject json) {
        if (json == null) return null;
        Source source = new Source();
        source.id = json.optString("id", "");
        source.name = json.optString("name", "未命名书源");
        source.icon = json.optString("icon", source.name.isEmpty() ? "书" : source.name.substring(0, 1));
        source.description = json.optString("description", "");
        source.baseUrl = json.optString("baseUrl", "");
        source.importUrl = json.optString("importUrl", "");
        source.engine = json.optString("engine", "html");
        source.enabled = json.optBoolean("enabled", true);
        source.legacy = json.optBoolean("legacy", false);
        source.config = json.optJSONObject("config");
        if (source.config == null) source.config = new JSONObject();
        JSONArray warnings = json.optJSONArray("warnings");
        if (warnings != null) {
            for (int i = 0; i < warnings.length(); i++) source.warnings.add(warnings.optString(i));
        }
        return source;
    }

    public String host() {
        try {
            String host = URI.create(baseUrl).getHost();
            if (host == null) return baseUrl;
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception error) {
            return baseUrl;
        }
    }

    public String typeLabel() {
        if (legacy) return "Legado 兼容";
        return "json".equals(engine) ? "JSON 接口" : "HTML 书源";
    }
}
