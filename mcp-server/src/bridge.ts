import type { Config } from "./config.js";

export class BridgeError extends Error {
  constructor(public code: string, message: string) { super(message); }
}

export interface Bridge {
  call(tool: string, args: Record<string, unknown>): Promise<unknown>;
}

/** HTTP client for the Fabric addon. One POST /rpc per tool call. */
export class HttpBridge implements Bridge {
  constructor(private cfg: Config) {}

  async call(tool: string, args: Record<string, unknown>): Promise<unknown> {
    const url = `http://${this.cfg.host}:${this.cfg.port}/rpc`;
    let res: Response;
    try {
      res = await fetch(url, {
        method: "POST",
        headers: { "content-type": "application/json", authorization: `Bearer ${this.cfg.token}` },
        body: JSON.stringify({ tool, args }),
        signal: AbortSignal.timeout(this.cfg.timeoutMs),
      });
    } catch (e) {
      const name = (e as Error).name;
      if (name === "TimeoutError") throw new BridgeError("timeout", `Minecraft did not answer within ${this.cfg.timeoutMs} ms`);
      throw new BridgeError("unreachable", `Cannot reach the Minecraft bridge at ${url}. Is Minecraft running with the addon installed?`);
    }
    if (res.status === 401) throw new BridgeError("unauthorized", "Bridge rejected the token (check BBS_MCP_TOKEN).");
    let body: any;
    try { body = await res.json(); } catch { throw new BridgeError("bad_response", `Bridge returned non-JSON (HTTP ${res.status})`); }
    if (!body.ok) throw new BridgeError(body.error?.code ?? "error", body.error?.message ?? "Unknown bridge error");
    return body.result;
  }
}
