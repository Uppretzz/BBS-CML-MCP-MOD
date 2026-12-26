package dev.bbsmcp;

import dev.bbsmcp.tools.MinecraftTools;
import dev.bbsmcp.tools.MinecraftWriteTools;
import net.fabricmc.loader.api.FabricLoader;

import java.util.LinkedHashMap;
import java.util.Map;

/** Handler lookup. Names here must equal IMPLEMENTED in mcp-server/src/manifest.ts (checked by tests). */
public final class ToolRegistry {
    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public ToolRegistry() {
        MinecraftTools.register(this);
        MinecraftWriteTools.register(this);
        // BBS classes are only touched when BBS is installed, so a missing BBS cannot crash the game.
        if (FabricLoader.getInstance().isModLoaded("bbs")) {
            registerBbsModule("read tools", () -> dev.bbsmcp.bbs.BbsTools.register(this));
            registerBbsModule("write tools", () -> dev.bbsmcp.bbs.BbsWriteTools.register(this));
            registerBbsModule("scene tools", () -> dev.bbsmcp.bbs.SceneTools.register(this));
            registerBbsModule("universal tools", () -> dev.bbsmcp.bbs.BbsUniversalTools.register(this));
        }
    }

    private void registerBbsModule(String module, Runnable registration) {
        try {
            registration.run();
        } catch (Throwable t) {
            // Isolate optional BBS modules: an API mismatch in one module must not disable the others.
            BridgeMod.LOG.error("BBS {} could not be registered; other bridge tools remain available", module, t);
        }
    }

    public void add(String name, Tool tool) { tools.put(name, tool); }
    public Tool get(String name) { return tools.get(name); }
}
