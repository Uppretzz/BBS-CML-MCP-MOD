# Instalasi di Windows 11 (ringkas)

Panduan lengkap ada di [USAGE.md](USAGE.md). Ringkasnya:

1. Pasang Minecraft 1.20.1 + Fabric Loader + Fabric API, dan mod BBS CML untuk 1.20.1.
2. Taruh `bbs-minecraft-mcp-bridge-1.20.1.jar` di `%APPDATA%\.minecraft\mods`.
3. Masuk ke dunia singleplayer (Allow Cheats: ON), tekan **Esc**, klik tombol **MCP** di pojok kiri atas.
4. Klik **Start MCP server**, lalu **Copy OpenCode config** dan tempel ke `opencode.jsonc` proyek Anda.
5. Jalankan `opencode mcp list` untuk memastikan server `minecraft` terhubung.
