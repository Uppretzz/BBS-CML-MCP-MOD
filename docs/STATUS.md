# Status (jujur)

| Bagian | Keadaan |
|---|---|
| Server MCP bawaan mod (`/mcp`, JSON-RPC, token, rate limit) | Ditulis. **Belum dikompilasi** dan belum diuji (Gson/Minecraft tidak tersedia di sandbox) |
| GUI (layar, tombol Pause, F8, `/bbsmcp`) | Ditulis. **Belum dikompilasi**, belum dilihat di game |
| 52 tool (Minecraft, BBS, scene) | Semua punya handler Java. Method BBS diverifikasi ada di source branch 1.20.1 (commit `365fc09`); nama Yarn 1.20.1 ditulis dari pengetahuan, **belum diverifikasi kompiler** |
| Adaptor stdio Node (opsional) | Build + typecheck + 13 tes lulus + handshake stdio nyata |
| GitHub Actions | Ditulis, **belum pernah dijalankan** |
| Repo GitHub / rilis / JAR | **Belum dibuat** |
| Tes di dalam game | **Belum dilakukan** |

Terverifikasi di sandbox: tes manifest↔Java (nama handler sama persis), skema JSON sinkron, validasi input,
izin read-only, alur `confirm`, penanganan token salah / game tidak terjangkau.

Belum ada: tool memutar/menghentikan film, keyframe pose per-bone, kamera/view pemain (`minecraft_get_camera` dkk),
pengaturan game mode/gamerule, interaksi item/entitas, pemindahan entitas. Tool ini ada di daftar permintaan awal
tetapi belum dibuat.
