#!/usr/bin/env node
import { StdioServerTransport } from "@modelcontextprotocol/sdk/server/stdio.js";
import { loadConfig } from "./config.js";
import { HttpBridge } from "./bridge.js";
import { createServer } from "./server.js";

const cfg = loadConfig();
if (!cfg.token) {
  console.error("BBS_MCP_TOKEN is not set; the addon requires a token.");
  process.exit(1);
}
const server = createServer(cfg, new HttpBridge(cfg));
await server.connect(new StdioServerTransport());
// stdout is reserved for MCP framing; log to stderr only.
console.error(`bbs-minecraft-mcp ready (permissions=${cfg.permissions}, bridge=${cfg.host}:${cfg.port})`);
