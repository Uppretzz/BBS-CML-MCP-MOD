// Single source of truth -> JSON consumed by (a) docs and (b) the Java addon, which serves tools/list from it.
import { TOOLS, IMPLEMENTED } from "./dist/manifest.js";
import { z } from "zod";
import { writeFileSync, mkdirSync } from "node:fs";

const impl = TOOLS.filter((t) => IMPLEMENTED.has(t.name));
const addonTools = impl.map((t) => ({
  name: t.name, description: `${t.description} [${t.access}, ${t.authority}]`, access: t.access, authority: t.authority,
  inputSchema: z.toJSONSchema(z.object(t.shape), { target: "draft-7", io: "input" }),
}));
mkdirSync(new URL("../addon/src/main/resources/", import.meta.url), { recursive: true });
writeFileSync(new URL("../addon/src/main/resources/bbs_mcp_tools.json", import.meta.url), JSON.stringify(addonTools, null, 1) + "\n");
writeFileSync(new URL("../docs/tools.json", import.meta.url),
  JSON.stringify(TOOLS.map(({ name, access, authority, description }) => ({ name, access, authority, description, implemented: IMPLEMENTED.has(name) })), null, 2) + "\n");
console.log(`exported ${addonTools.length} implemented of ${TOOLS.length} tools`);
