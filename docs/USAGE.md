# Panduan Pemakaian — BBS Minecraft MCP Bridge

## 1. Cara kerjanya (singkat)

Mod ini menjalankan **server MCP kecil di dalam Minecraft**, hanya di komputer Anda (`127.0.0.1`).
Anda menekan tombol **Start** di GUI, lalu menyalin **URL + token** ke OpenCode. Setelah itu OpenCode bisa
memanggil tool seperti `minecraft_get_world_info` atau `bbs_get_project` dan menerima hasil asli dari game.

Tidak perlu Node.js untuk mode ini.

## 2. Persyaratan

* Minecraft Java 1.20.1, Fabric Loader, Fabric API
* Mod **BBS CML 3.0** untuk 1.20.1 (opsional; tanpa BBS, tool `bbs_*` dan `scene_*` otomatis nonaktif)
* Java 17 untuk **bermain** (Minecraft 1.20.1), OpenCode
* **JDK 21** hanya jika Anda membangun mod dari source sendiri (Fabric Loom 1.17 + Gradle 9 membutuhkannya; hasil kompilasi tetap Java 17)

## 3. Instalasi

1. Taruh di `%APPDATA%\.minecraft\mods`: JAR BBS CML 1.20.1 dan `bbs-minecraft-mcp-bridge-1.20.1.jar`.
2. Jalankan Minecraft dengan profil Fabric. Cek `logs/latest.log`, harus ada baris `bbs_mcp_bridge`.
3. Pertama kali jalan, mod membuat `config/bbs_mcp_bridge.json` dengan **token acak**.

## 4. Memakai GUI

Buka layar kontrol dengan salah satu cara:

* tekan **Esc**, lalu klik tombol **MCP** (pojok kiri atas menu Pause)
* tekan **F8** (bisa diganti di Options → Controls → "BBS MCP Bridge")
* ketik perintah **`/bbsmcp`** di chat

Isi layar:

| Tombol | Fungsi |
|---|---|
| **Start / Stop MCP server** | Menyalakan atau mematikan server MCP |
| **Copy URL** / **Copy token** | Menyalin ke clipboard |
| **Show token / New token** | Menampilkan token; membuat token baru (server di-restart otomatis) |
| **Copy OpenCode config** | Menyalin konfigurasi OpenCode lengkap dengan token |
| **Permissions** | `read-only` → `modify` → `full` (klik untuk berganti) |
| **Start automatically** | Server menyala sendiri saat game dibuka (default OFF) |

Layar juga menampilkan status, apakah BBS terdeteksi, jenis dunia, jumlah request, dan tool terakhir yang dipanggil.

## 5. Menghubungkan OpenCode

1. Di layar MCP klik **Start**, lalu **Copy OpenCode config**.
2. Tempel ke `opencode.jsonc` di folder proyek Anda (atau gabungkan ke konfigurasi yang sudah ada).
   Contoh ada di [`opencode.jsonc`](opencode.jsonc).
3. Jalankan `opencode mcp list`. Server `minecraft` harus tampil terhubung.
4. Mulai OpenCode dan minta, misalnya: *"Inspect my current Minecraft world."*

Format di atas adalah format OpenCode terbaru (`mcp.servers`). Jika `opencode --version` Anda lama,
formatnya bisa berbeda; cek <https://opencode.ai/docs/mcp-servers/>.

**Penting:** tekan **F3 + P** di game agar Minecraft tidak pause saat jendelanya tidak aktif. Kalau game pause,
perintah dari OpenCode tidak diproses dan akan timeout.

## 6. Izin (Permissions)

| Mode | Boleh |
|---|---|
| `read-only` | Hanya tool baca. Tool tulis disembunyikan dan ditolak. |
| `modify` | Baca + ubah dunia/BBS. `minecraft_execute_command` hanya untuk perintah bangunan/gameplay (fill, setblock, summon, tp, give, time, weather, dll). |
| `full` | Seperti `modify`, plus perintah apa pun **kecuali** administrasi server (`stop`, `op`, `ban`, `whitelist`, `kick`, dll yang selalu diblokir). |

Aturan tambahan: tool destruktif (`minecraft_remove_entity`, `bbs_delete_keyframe`, `bbs_delete_clip`, `scene_remove_actor`)
wajib `confirm=true`. `fill_region` / `replace_blocks` di atas 4096 blok juga wajib `confirm=true`; batas keras 100.000 blok.

## 7. Contoh perintah

| Anda ketik di OpenCode | Tool yang dipakai |
|---|---|
| "Inspect my current Minecraft world" | `minecraft_get_world_info`, `minecraft_get_player_info`, `minecraft_list_entities` |
| "Set the time to daytime" | `minecraft_set_time` (perlu cheat/OP) |
| "Build a small stone house next to me" | `minecraft_get_player_info` lalu `minecraft_fill_region`, `minecraft_set_block` |
| "Spawn 3 villagers near me" | `minecraft_spawn_entity` |
| "Find the BBS model named Kupret" | `bbs_list_models` |
| "Read all bones in the model" | `bbs_get_model_bones` |
| "Make a film called demo and add Kupret at my position" | `bbs_create_project`, `scene_create_actor` |
| "Move Kupret's right arm up 45 degrees" | `bbs_set_bone_transform` (rotasi dalam **derajat**) |
| "Make Kupret walk forward over 3 seconds" | `bbs_add_keyframe` pada channel `z` (20 tick = 1 detik), `bbs_set_interpolation` |
| "Put the camera in front of Kupret" | `scene_set_camera_target` atau `bbs_create_camera_clip` |
| "Save the BBS project" | `bbs_save_project` |
| "Inspect the scene and tell me what's missing" | `scene_get_overview`, `scene_list_actors` |

## 8. Batasan yang perlu Anda tahu

* **Mengubah dunia** (blok, spawn, teleport, give item) hanya jalan di **singleplayer** dengan cheat/OP, karena
  butuh server bawaan. Di multiplayer hanya `minecraft_execute_command` yang bisa dipakai, dan izin server tetap berlaku.
  Mod tidak pernah melewati sistem izin.
* **Aktor BBS bukan otomatis entitas Minecraft.** Aktor (replay) baru punya entitas hidup ketika film diputar.
  Pada BBS CML 3.0, relasi replay-ke-ActorEntity belum dapat dipastikan melalui API publik; tool melaporkannya sebagai `unknown`, bukan menebak.
* Jika film sedang **terbuka di editor BBS**, perubahan dilakukan pada film yang terbuka itu lalu disimpan lewat editor.
  Tampilan timeline mungkin baru segar setelah Anda menutup dan membuka ulang film.
* `bbs_set_bone_transform` mengubah **pose statis** model, bukan animasi. Untuk gerakan sepanjang waktu pakai keyframe
  pada channel replay (`x`, `y`, `z`, `yaw`, `pitch`, `headYaw`, `bodyYaw`).
* Belum ada tool untuk memutar/menghentikan film, membuat keyframe pose per-bone, atau memindahkan kamera pemain.
* Hasil `minecraft_execute_command` tidak dikonfirmasi langsung; baca balasan game lewat `minecraft_get_chat_history`.

## 9. Pemecahan masalah

| Gejala | Solusi |
|---|---|
| `opencode mcp list` gagal / `unreachable` | Pastikan tombol **Start** sudah ditekan dan status RUNNING. Cek port di layar MCP. |
| `401 unauthorized` | Token di `opencode.jsonc` berbeda dengan token di layar. Klik **Copy OpenCode config** lagi. |
| "Port … is already in use" | Ubah `port` di `config/bbs_mcp_bridge.json`, restart game. |
| `permission_denied` | Dunia tanpa cheat, atau mode `read-only`. Aktifkan cheat / ubah izin. |
| `server_authority_required` | Anda di multiplayer; gunakan `minecraft_execute_command`. |
| `timeout` | Game sedang pause atau minimize. Tekan F3+P. |
| Tool `bbs_*` tidak muncul | BBS tidak terpasang atau versinya tidak cocok; lihat `logs/latest.log` untuk `BBS detected but its API did not match`. |
| `chunk_not_loaded` | Dekati area tersebut agar chunk termuat. |

## 10. Keamanan

* Server hanya mengikat `127.0.0.1`; permintaan dengan header `Host`/`Origin` non-lokal ditolak.
* Semua request wajib `Authorization: Bearer <token>`; ada rate limit (40 req/detik) dan batas payload 256 KiB.
* Tidak ada eksekusi shell, Java, atau JavaScript. Perintah game memakai sistem perintah Minecraft biasa.
* Jangan membagikan token Anda. Klik **New token** jika bocor.

## 11. Build dari source (GitHub Actions)

```bash
git init && git add . && git commit -m "init"
git branch -M main
git remote add origin https://github.com/<user>/bbs-minecraft-mcp-bridge.git
git push -u origin main
```

Tab **Actions** akan membuat artefak `addon-jar` (`bbs-minecraft-mcp-bridge-1.20.1.jar` + `.sha256`).
Untuk rilis: `git tag v0.2.0 && git push origin v0.2.0`.
Workflow memakai JDK 21 dan membangun BBS CML (branch 1.20.1, commit dipin di `BBS_REF` pada `build.yml`) sendiri sebagai dependensi compile-only; BBS **tidak** dibundel ke JAR kita.

## 12. Adaptor stdio Node (opsional)

Untuk klien MCP yang hanya mendukung stdio: `cd mcp-server && npm ci && npm run build`, lalu jalankan
`node dist/index.js` dengan env `BBS_MCP_TOKEN` (token yang sama) dan `BBS_MCP_PORT`. Ia meneruskan ke endpoint `/rpc` mod.
