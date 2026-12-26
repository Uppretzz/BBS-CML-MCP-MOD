package dev.bbsmcp;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Tool names, descriptions and JSON schemas. Generated from mcp-server/src/manifest.ts into bbs_mcp_tools.json. */
public final class ToolCatalog {
    public static final class Entry {
        public final String name, description, access;
        public final JsonObject inputSchema;
        Entry(JsonObject o) {
            name = o.get("name").getAsString();
            description = o.get("description").getAsString();
            access = o.get("access").getAsString();
            inputSchema = o.getAsJsonObject("inputSchema");
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public static ToolCatalog load() throws Exception {
        ToolCatalog c = new ToolCatalog();
        try (var in = ToolCatalog.class.getResourceAsStream("/bbs_mcp_tools.json")) {
            if (in == null) throw new IllegalStateException("bbs_mcp_tools.json missing from jar");
            JsonArray arr = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonArray.class);
            for (JsonElement e : arr) { Entry en = new Entry(e.getAsJsonObject()); c.entries.put(en.name, en); }
        }
        return c;
    }

    public Entry get(String name) { return entries.get(name); }
    public Iterable<Entry> all() { return entries.values(); }
}
