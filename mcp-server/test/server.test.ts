import { describe, it, expect, beforeAll, afterAll } from "vitest";
import http from "node:http";
import { AddressInfo } from "node:net";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { InMemoryTransport } from "@modelcontextprotocol/sdk/inMemory.js";
import { createServer } from "../src/server.js";
import { HttpBridge } from "../src/bridge.js";
import { loadConfig, type Config } from "../src/config.js";
import { TOOLS, IMPLEMENTED } from "../src/manifest.js";

const calls: any[] = [];
let mock: http.Server;
let port = 0;

beforeAll(async () => {
  mock = http.createServer((req, res) => {
    let b = "";
    req.on("data", (c) => (b += c));
    req.on("end", () => {
      if (req.headers.authorization !== "Bearer secret") { res.writeHead(401).end("{}"); return; }
      const { tool, args } = JSON.parse(b);
      calls.push({ tool, args });
      res.setHeader("content-type", "application/json");
      if (tool === "minecraft_get_block") return res.end(JSON.stringify({ ok: true, result: { block: "minecraft:stone" } }));
      if (tool === "bbs_get_project") return res.end(JSON.stringify({ ok: false, error: { code: "not_found", message: "film missing" } }));
      res.end(JSON.stringify({ ok: true, result: { tool } }));
    });
  });
  await new Promise<void>((r) => mock.listen(0, "127.0.0.1", r));
  port = (mock.address() as AddressInfo).port;
});
afterAll(() => mock.close());

async function connect(over: Partial<Config> = {}, token = "secret", extra: string[] = []) {
  const cfg: Config = { ...loadConfig({}), port, token, timeoutMs: 2000, ...over };
  const server = createServer(cfg, new HttpBridge(cfg), new Set([...IMPLEMENTED, ...extra]));
  const [a, b] = InMemoryTransport.createLinkedPair();
  const client = new Client({ name: "t", version: "0" });
  await Promise.all([server.connect(a), client.connect(b)]);
  return client;
}

describe("config", () => {
  it("rejects non-loopback hosts", () => {
    expect(() => loadConfig({ BBS_MCP_HOST: "0.0.0.0" })).toThrow();
  });
  it("defaults to 127.0.0.1", () => expect(loadConfig({}).host).toBe("127.0.0.1"));
});

describe("tool listing", () => {
  it("lists exactly the implemented tools", async () => {
    const c = await connect();
    const { tools } = await c.listTools();
    expect(tools.map((t) => t.name).sort()).toEqual([...IMPLEMENTED].sort());
    expect(new Set(TOOLS.map((t) => t.name)).size).toBe(TOOLS.length);
  });
  it("hides write tools in read-only mode", async () => {
    const c = await connect({ permissions: "read-only" });
    const { tools } = await c.listTools();
    expect(tools.length).toBeGreaterThan(0);
    expect(tools.every((t) => t.annotations?.readOnlyHint === true)).toBe(true);
  });
});

describe("calls", () => {
  it("forwards a call with auth and returns the result", async () => {
    const c = await connect();
    const r: any = await c.callTool({ name: "minecraft_get_block", arguments: { x: 1, y: 64, z: 2 } });
    expect(JSON.parse(r.content[0].text).block).toBe("minecraft:stone");
    expect(calls.at(-1)).toEqual({ tool: "minecraft_get_block", args: { x: 1, y: 64, z: 2 } });
  });
  it("rejects invalid input before reaching the bridge", async () => {
    const c = await connect();
    const before = calls.length;
    const r: any = await c.callTool({ name: "minecraft_set_time", arguments: { time: 99999 } });
    expect(r.isError).toBe(true);
    expect(calls.length).toBe(before);
  });
  it("requires confirm for destructive tools", async () => {
    const c = await connect();
    const before = calls.length;
    const r: any = await c.callTool({ name: "minecraft_remove_entity",
      arguments: { uuid: "00000000-0000-4000-8000-000000000000" } });
    expect(r.isError).toBe(true);
    expect(r.content[0].text).toContain("confirmation_required");
    expect(calls.length).toBe(before);
    const ok: any = await c.callTool({ name: "minecraft_remove_entity",
      arguments: { uuid: "00000000-0000-4000-8000-000000000000", confirm: true } });
    expect(ok.isError).toBeFalsy();
  });
  it("surfaces bridge errors structurally", async () => {
    const c = await connect();
    const r: any = await c.callTool({ name: "bbs_get_project", arguments: { film: "nope" } });
    expect(r.isError).toBe(true);
    expect(JSON.parse(r.content[0].text).error).toBe("not_found");
  });
  it("reports a bad token", async () => {
    const c = await connect({}, "wrong");
    const r: any = await c.callTool({ name: "minecraft_status", arguments: {} });
    expect(JSON.parse(r.content[0].text).error).toBe("unauthorized");
  });
  it("reports an unreachable game", async () => {
    const c = await connect({ port: 1 });
    const r: any = await c.callTool({ name: "minecraft_status", arguments: {} });
    expect(JSON.parse(r.content[0].text).error).toBe("unreachable");
  });
});
