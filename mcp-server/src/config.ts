export type PermissionLevel = "read-only" | "modify" | "full";

export interface Config {
  host: string;
  port: number;
  token: string;
  permissions: PermissionLevel;
  timeoutMs: number;
}

/** Configuration comes from env vars only; the bridge host is forced to loopback. */
export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const host = env.BBS_MCP_HOST ?? "127.0.0.1";
  if (!["127.0.0.1", "localhost", "::1"].includes(host)) {
    throw new Error(`BBS_MCP_HOST must be a loopback address, got "${host}"`);
  }
  const port = Number(env.BBS_MCP_PORT ?? 25599);
  if (!Number.isInteger(port) || port < 1024 || port > 65535) {
    throw new Error(`BBS_MCP_PORT invalid: ${env.BBS_MCP_PORT}`);
  }
  const permissions = (env.BBS_MCP_PERMISSIONS ?? "modify") as PermissionLevel;
  if (!["read-only", "modify", "full"].includes(permissions)) {
    throw new Error(`BBS_MCP_PERMISSIONS must be read-only | modify | full`);
  }
  return {
    host, port, permissions,
    token: env.BBS_MCP_TOKEN ?? "",
    timeoutMs: Number(env.BBS_MCP_TIMEOUT_MS ?? 10000),
  };
}
