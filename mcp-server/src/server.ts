import { McpServer } from "@modelcontextprotocol/sdk/server/mcp.js";
import type { Config, PermissionLevel } from "./config.js";
import { BridgeError, type Bridge } from "./bridge.js";
import { TOOLS, IMPLEMENTED, type Access } from "./manifest.js";

const allowed: Record<PermissionLevel, Access[]> = {
  "read-only": ["read"],
  modify: ["read", "modify", "destructive"],
  full: ["read", "modify", "destructive"],
};

const text = (v: unknown, isError = false) => ({
  content: [{ type: "text" as const, text: typeof v === "string" ? v : JSON.stringify(v, null, 2) }],
  ...(isError ? { isError: true } : {}),
});

export function createServer(cfg: Config, bridge: Bridge, implemented: ReadonlySet<string> = IMPLEMENTED): McpServer {
  const server = new McpServer({ name: "bbs-minecraft-mcp-bridge", version: "0.1.0" });

  for (const def of TOOLS) {
    if (!implemented.has(def.name)) continue;
    if (!allowed[cfg.permissions].includes(def.access)) continue;

    server.registerTool(
      def.name,
      {
        description: `${def.description} [${def.access}, ${def.authority}]`,
        inputSchema: def.shape,
        annotations: {
          readOnlyHint: def.access === "read",
          destructiveHint: def.access === "destructive",
          openWorldHint: false,
        },
      },
      async (args: Record<string, unknown>) => {
        if (def.access === "destructive" && args.confirm !== true) {
          return text({ error: "confirmation_required",
            message: `${def.name} is destructive. Repeat the call with confirm=true after the user agrees.` }, true);
        }
        try {
          return text(await bridge.call(def.name, args));
        } catch (e) {
          if (e instanceof BridgeError) return text({ error: e.code, message: e.message }, true);
          return text({ error: "internal", message: String((e as Error).message ?? e) }, true);
        }
      },
    );
  }
  return server;
}
