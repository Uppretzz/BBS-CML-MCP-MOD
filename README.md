# BBS Minecraft MCP Bridge

Mod Fabric (Minecraft 1.20.1) yang menjalankan **server MCP lokal di dalam game**, sehingga OpenCode bisa
memeriksa dan mengendalikan Minecraft **dan** BBS CML sekaligus. Ada layar GUI untuk Start/Stop dan menyalin token.

```
OpenCode --(MCP, HTTP 127.0.0.1 + token)--> mod di dalam Minecraft --> Minecraft + BBS CML
```

* Panduan lengkap: [`docs/USAGE.md`](docs/USAGE.md)
* Status jujur (apa yang sudah dan belum terbukti): [`docs/STATUS.md`](docs/STATUS.md)
* Daftar tool: [`docs/tools.json`](docs/tools.json) (dibuat dari `mcp-server/src/manifest.ts`)
* `mcp-server/` adalah **adaptor stdio opsional** (Node.js). Tidak diperlukan jika memakai mode remote bawaan mod.
