import { describe, it, expect } from "vitest";
import { readFileSync, readdirSync, statSync } from "node:fs";
import { join } from "node:path";
import { IMPLEMENTED, TOOLS } from "../src/manifest.js";

function javaFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((f) => {
    const p = join(dir, f);
    return statSync(p).isDirectory() ? javaFiles(p) : p.endsWith(".java") ? [p] : [];
  });
}

describe("manifest <-> Java registry", () => {
  const src = javaFiles(new URL("../../addon/src/main/java", import.meta.url).pathname).map((f) => readFileSync(f, "utf8")).join("\n");
  const javaNames = new Set([...src.matchAll(/\br\.add\("([a-z_]+)",\s*\(a, mc\)/g)].map((m) => m[1]));

  it("every implemented tool has a Java handler and vice versa", () => {
    expect([...javaNames].sort()).toEqual([...IMPLEMENTED].sort());
  });
  it("implemented tools exist in the manifest", () => {
    const all = new Set(TOOLS.map((t) => t.name));
    for (const n of IMPLEMENTED) expect(all.has(n), n).toBe(true);
  });
  it("addon JSON resource lists exactly the implemented tools (run `npm run export-tools` if this fails)", () => {
    const res = JSON.parse(readFileSync(new URL("../../addon/src/main/resources/bbs_mcp_tools.json", import.meta.url), "utf8"));
    expect(res.map((t: any) => t.name).sort()).toEqual([...IMPLEMENTED].sort());
    for (const t of res) expect(t.inputSchema.type).toBe("object");
  });
});
