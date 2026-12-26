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
            try {
                dev.bbsmcp.bbs.BbsTools.register(this);
                dev.bbsmcp.bbs.BbsWriteTools.register(this);
                dev.bbsmcp.bbs.SceneTools.register(this);
            } catch (Throwable t) {
                BridgeMod.LOG.error("BBS detected but its API did not match; BBS tools disabled", t);
            }
        }
    }

    public void add(String name, Tool tool) { tools.put(name, tool); }
    public Tool get(String name) { return tools.get(name); }
}
