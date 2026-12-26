package dev.bbsmcp;

import com.google.gson.*;

import java.util.List;
import java.util.Set;

/** Minimal MCP server over JSON-RPC 2.0 (Streamable HTTP, JSON responses). */
public final class McpProtocol {
    private static final Gson GSON = new Gson();
    private static final List<String> VERSIONS = List.of("2025-06-18", "2025-03-26", "2024-11-05");

    private McpProtocol() {}

    /** @return response object, or null for notifications (HTTP 202). */
    public static JsonObject handle(JsonObject req, BridgeService svc) {
        JsonElement id = req.get("id");
        String method = req.has("method") ? req.get("method").getAsString() : null;
        if (method == null) return null;                       // a response from the client; ignore
        if (id == null) return null;                            // notification (e.g. notifications/initialized)

        try {
            JsonObject params = req.has("params") && req.get("params").isJsonObject() ? req.getAsJsonObject("params") : new JsonObject();
            switch (method) {
                case "initialize": return result(id, initialize(params));
                case "ping": return result(id, new JsonObject());
                case "tools/list": return result(id, listTools(svc));
                case "tools/call": return callTool(id, params, svc);
                default: return error(id, -32601, "Method not found: " + method);
            }
        } catch (Exception e) {
            return error(id, -32603, "Internal error: " + e);
        }
    }

    private static JsonObject initialize(JsonObject params) {
        String wanted = params.has("protocolVersion") ? params.get("protocolVersion").getAsString() : VERSIONS.get(0);
        JsonObject r = new JsonObject();
        r.addProperty("protocolVersion", VERSIONS.contains(wanted) ? wanted : VERSIONS.get(0));
        JsonObject caps = new JsonObject();
        JsonObject tools = new JsonObject();
        tools.addProperty("listChanged", false);
        caps.add("tools", tools);
        r.add("capabilities", caps);
        JsonObject info = new JsonObject();
        info.addProperty("name", "bbs-minecraft-mcp-bridge");
        info.addProperty("version", "0.3.0");
        r.add("serverInfo", info);
        r.addProperty("instructions",
            "Controls a running Minecraft 1.20.1 client and BBS CML. In BBS a project is a 'film' and an actor is a 'replay'. " +
            "Rotations for bone transforms are in degrees. World-changing tools need a singleplayer world with cheats/OP. " +
            "Destructive tools need confirm=true after the user agrees.");
        return r;
    }

    private static JsonObject listTools(BridgeService svc) {
        JsonArray arr = new JsonArray();
        for (ToolCatalog.Entry e : svc.visibleTools()) {
            JsonObject t = new JsonObject();
            t.addProperty("name", e.name);
            t.addProperty("description", e.description);
            JsonObject schema = e.inputSchema.deepCopy();
            schema.remove("$schema");
            t.add("inputSchema", schema);
            JsonObject ann = new JsonObject();
            ann.addProperty("readOnlyHint", e.access.equals("read"));
            ann.addProperty("destructiveHint", e.access.equals("destructive"));
            t.add("annotations", ann);
            arr.add(t);
        }
        JsonObject r = new JsonObject();
        r.add("tools", arr);
        return r;
    }

    private static JsonObject callTool(JsonElement id, JsonObject params, BridgeService svc) {
        if (!params.has("name")) return error(id, -32602, "Missing tool name");
        String name = params.get("name").getAsString();
        if (!svc.has(name)) return error(id, -32602, "Unknown tool: " + name);
        JsonObject args = params.has("arguments") && params.get("arguments").isJsonObject() ? params.getAsJsonObject("arguments") : new JsonObject();

        boolean isError = false;
        Object payload;
        try {
            payload = svc.invoke(name, args);
        } catch (ToolException te) {
            isError = true;
            payload = java.util.Map.of("error", te.code, "message", te.getMessage());
        }
        JsonObject content = new JsonObject();
        content.addProperty("type", "text");
        content.addProperty("text", new GsonBuilder().setPrettyPrinting().create().toJson(payload));
        JsonArray arr = new JsonArray();
        arr.add(content);
        JsonObject r = new JsonObject();
        r.add("content", arr);
        r.addProperty("isError", isError);
        return result(id, r);
    }

    static JsonObject result(JsonElement id, JsonObject result) {
        JsonObject o = new JsonObject();
        o.addProperty("jsonrpc", "2.0");
        o.add("id", id);
        o.add("result", result);
        return o;
    }

    static JsonObject error(JsonElement id, int code, String msg) {
        JsonObject o = new JsonObject();
        o.addProperty("jsonrpc", "2.0");
        o.add("id", id == null ? JsonNull.INSTANCE : id);
        JsonObject e = new JsonObject();
        e.addProperty("code", code);
        e.addProperty("message", msg);
        o.add("error", e);
        return o;
    }
}
