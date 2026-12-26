package dev.bbsmcp;

import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Owns config, tool catalog/registry, the HTTP server lifecycle and the single tool-invocation path. */
public final class BridgeService {
    public static final BridgeService INSTANCE = new BridgeService();

    private Config config;
    private ToolCatalog catalog;
    private ToolRegistry registry;
    private BridgeHttpServer http;

    public final AtomicLong requestCount = new AtomicLong();
    public volatile String lastTool = "-";
    public volatile String lastError = "";

    private BridgeService() {}

    public synchronized void init() throws Exception {
        if (config != null) return;   // no duplicate initialisation
        config = Config.load();
        catalog = ToolCatalog.load();
        registry = new ToolRegistry();
    }

    public Config config() { return config; }
    public boolean isRunning() { return http != null; }
    public String url() { return "http://127.0.0.1:" + config.port + "/mcp"; }

    /** @return null on success, otherwise a human readable error. */
    public synchronized String start() {
        if (http != null) return null;
        try {
            http = new BridgeHttpServer(this);
            http.start(config.port);
            lastError = "";
            BridgeMod.LOG.info("MCP bridge listening on {}", url());
            return null;
        } catch (Throwable t) {
            http = null;
            lastError = t instanceof java.net.BindException ? "Port " + config.port + " is already in use" : String.valueOf(t.getMessage());
            BridgeMod.LOG.error("MCP bridge failed to start", t);
            return lastError;
        }
    }

    public synchronized void stop() {
        if (http != null) { http.stop(); http = null; BridgeMod.LOG.info("MCP bridge stopped"); }
    }

    public synchronized String regenerateToken() {
        boolean was = isRunning();
        stop();
        config.token = Config.newToken();
        config.save();
        if (was) start();
        return config.token;
    }

    public List<ToolCatalog.Entry> visibleTools() {
        List<ToolCatalog.Entry> out = new ArrayList<>();
        for (ToolCatalog.Entry e : catalog.all()) {
            if (registry.get(e.name) == null) continue;                              // only real handlers
            if (config.permission() == Permission.READ_ONLY && !e.access.equals("read")) continue;
            out.add(e);
        }
        return out;
    }

    public boolean has(String name) {
        ToolCatalog.Entry e = catalog.get(name);
        return e != null && registry.get(name) != null;
    }

    /** Validates permission and confirmation, hops to the client thread, waits for the result. */
    public Object invoke(String name, JsonObject args) throws ToolException {
        ToolCatalog.Entry entry = catalog.get(name);
        Tool tool = registry.get(name);
        if (entry == null || tool == null) throw new ToolException("unknown_tool", "No implementation for " + name);
        if (config.permission() == Permission.READ_ONLY && !entry.access.equals("read"))
            throw new ToolException("permission_denied", "Bridge is in read-only mode; change it in the BBS MCP screen.");
        if (entry.access.equals("destructive") && !(args.has("confirm") && args.get("confirm").getAsBoolean()))
            throw new ToolException("confirmation_required", name + " is destructive. Ask the user, then repeat with confirm=true.");

        requestCount.incrementAndGet();
        lastTool = name;
        MinecraftClient mc = MinecraftClient.getInstance();
        CompletableFuture<Object> f = new CompletableFuture<>();
        mc.execute(() -> {   // all game state is touched on the client thread only
            try {
                Object r = tool.run(args, mc);
                if (r instanceof CompletionStage<?> cs) cs.whenComplete((v, e) -> { if (e != null) f.completeExceptionally(e); else f.complete(v); });
                else f.complete(r);
            } catch (Throwable t) { f.completeExceptionally(t); }
        });
        try {
            return f.get(20, TimeUnit.SECONDS);
        } catch (TimeoutException te) {
            throw new ToolException("timeout", "Game did not process the request in 20 s (is the game paused or minimized? press F3+P to keep running)");
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new ToolException("interrupted", "Interrupted");
        } catch (ExecutionException ee) {
            Throwable c = ee.getCause();
            while (c instanceof CompletionException && c.getCause() != null) c = c.getCause();
            if (c instanceof ToolException te) throw te;
            BridgeMod.LOG.warn("Tool {} failed", name, c);
            throw new ToolException("internal", String.valueOf(c));
        }
    }
}
