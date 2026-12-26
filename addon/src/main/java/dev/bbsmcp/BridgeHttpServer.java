package dev.bbsmcp;

import com.google.gson.*;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Loopback-only HTTP server.
 *   POST /mcp    native MCP (Streamable HTTP) for OpenCode "remote" servers
 *   POST /rpc    {"tool","args"} adapter used by the optional Node stdio server
 *   GET  /health liveness, no auth, no data
 */
public final class BridgeHttpServer {
    private static final int MAX_BODY = 256 * 1024;
    private static final int MAX_PER_SECOND = 40;
    private static final Gson GSON = new Gson();

    private final BridgeService svc;
    private HttpServer http;
    private ExecutorService pool;
    private final AtomicLong windowStart = new AtomicLong(System.currentTimeMillis());
    private final AtomicLong windowCount = new AtomicLong();

    BridgeHttpServer(BridgeService svc) { this.svc = svc; }

    void start(int port) throws IOException {
        http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        pool = Executors.newFixedThreadPool(3, r -> { Thread t = new Thread(r, "bbs-mcp-http"); t.setDaemon(true); return t; });
        http.setExecutor(pool);
        http.createContext("/mcp", ex -> guarded(ex, this::mcp));
        http.createContext("/rpc", ex -> guarded(ex, this::rpc));
        http.createContext("/health", ex -> send(ex, 200, "{\"alive\":true}"));
        http.start();
    }

    void stop() {
        if (http != null) http.stop(0);
        if (pool != null) pool.shutdownNow();
        http = null; pool = null;
    }

    private interface Handler { void handle(HttpExchange ex, String body) throws Exception; }

    private void guarded(HttpExchange ex, Handler h) throws IOException {
        try {
            if (!"POST".equals(ex.getRequestMethod())) { send(ex, 405, "{\"error\":\"POST only\"}"); return; }
            if (!hostAndOriginOk(ex)) { send(ex, 403, "{\"error\":\"forbidden origin\"}"); return; }
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            byte[] given = (auth == null ? "" : auth).getBytes(StandardCharsets.UTF_8);
            byte[] want = ("Bearer " + svc.config().token).getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(given, want)) { send(ex, 401, "{\"error\":\"unauthorized\"}"); return; }
            if (!allow()) { send(ex, 429, "{\"error\":\"rate_limited\"}"); return; }
            byte[] raw = ex.getRequestBody().readNBytes(MAX_BODY + 1);
            if (raw.length > MAX_BODY) { send(ex, 413, "{\"error\":\"payload_too_large\"}"); return; }
            h.handle(ex, new String(raw, StandardCharsets.UTF_8));
        } catch (JsonParseException | IllegalStateException | NullPointerException e) {
            send(ex, 400, "{\"error\":\"bad_request\"}");
        } catch (Exception e) {
            BridgeMod.LOG.warn("HTTP handler error", e);
            send(ex, 500, "{\"error\":\"internal\"}");
        }
    }

    /** DNS-rebinding protection: only loopback Host and (if present) Origin values are accepted. */
    private boolean hostAndOriginOk(HttpExchange ex) {
        String host = ex.getRequestHeaders().getFirst("Host");
        if (host != null) {
            String h = host.contains(":") ? host.substring(0, host.lastIndexOf(':')) : host;
            if (!h.equals("127.0.0.1") && !h.equals("localhost") && !h.equals("[::1]")) return false;
        }
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null) return true;
        return origin.startsWith("http://127.0.0.1") || origin.startsWith("http://localhost") || origin.startsWith("http://[::1]");
    }

    private void mcp(HttpExchange ex, String body) throws Exception {
        JsonElement parsed = JsonParser.parseString(body);
        if (parsed.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement e : parsed.getAsJsonArray()) {
                JsonObject r = McpProtocol.handle(e.getAsJsonObject(), svc);
                if (r != null) out.add(r);
            }
            if (out.size() == 0) { sendEmpty(ex, 202); return; }
            send(ex, 200, GSON.toJson(out));
            return;
        }
        JsonObject r = McpProtocol.handle(parsed.getAsJsonObject(), svc);
        if (r == null) { sendEmpty(ex, 202); return; }
        send(ex, 200, GSON.toJson(r));
    }

    private void rpc(HttpExchange ex, String body) throws Exception {
        JsonObject req = JsonParser.parseString(body).getAsJsonObject();
        String tool = req.get("tool").getAsString();
        JsonObject args = req.has("args") && req.get("args").isJsonObject() ? req.getAsJsonObject("args") : new JsonObject();
        try {
            send(ex, 200, GSON.toJson(Map.of("ok", true, "result", svc.invoke(tool, args))));
        } catch (ToolException te) {
            send(ex, 200, GSON.toJson(Map.of("ok", false, "error", Map.of("code", te.code, "message", te.getMessage()))));
        }
    }

    private boolean allow() {
        long now = System.currentTimeMillis();
        if (now - windowStart.get() > 1000) { windowStart.set(now); windowCount.set(0); }
        return windowCount.incrementAndGet() <= MAX_PER_SECOND;
    }

    private static void send(HttpExchange ex, int status, String json) throws IOException {
        byte[] out = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(status, out.length);
        try (var os = ex.getResponseBody()) { os.write(out); }
    }

    private static void sendEmpty(HttpExchange ex, int status) throws IOException {
        ex.sendResponseHeaders(status, -1);
        ex.close();
    }
}
