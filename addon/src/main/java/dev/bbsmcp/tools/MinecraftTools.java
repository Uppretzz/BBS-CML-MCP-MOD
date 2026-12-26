package dev.bbsmcp.tools;

import com.google.gson.JsonObject;
import dev.bbsmcp.ToolException;
import dev.bbsmcp.ToolRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.SharedConstants;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;

import java.util.*;

/** Read-mostly Minecraft tools. All run on the client thread (see BridgeHttpServer). */
public final class MinecraftTools {
    private MinecraftTools() {}

    private static ClientWorld world(MinecraftClient mc) throws ToolException {
        if (mc.world == null) throw new ToolException("no_world", "No world is loaded");
        return mc.world;
    }
    private static ClientPlayerEntity player(MinecraftClient mc) throws ToolException {
        if (mc.player == null) throw new ToolException("no_player", "No local player");
        return mc.player;
    }
    private static int intArg(JsonObject a, String k) throws ToolException {
        if (!a.has(k)) throw new ToolException("bad_args", "Missing " + k);
        return a.get(k).getAsInt();
    }

    public static void register(ToolRegistry r) {
        r.add("minecraft_status", (a, mc) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("minecraftVersion", SharedConstants.getGameVersion().getName());
            m.put("worldLoaded", mc.world != null);
            m.put("playerPresent", mc.player != null);
            m.put("bbsLoaded", FabricLoader.getInstance().isModLoaded("bbs"));
            return m;
        });

        r.add("minecraft_get_runtime_info", (a, mc) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("java", System.getProperty("java.version"));
            m.put("minecraft", SharedConstants.getGameVersion().getName());
            ModContainer loader = FabricLoader.getInstance().getModContainer("fabricloader").orElse(null);
            m.put("fabricLoader", loader == null ? null : loader.getMetadata().getVersion().getFriendlyString());
            List<String> mods = new ArrayList<>();
            for (ModContainer c : FabricLoader.getInstance().getAllMods()) mods.add(c.getMetadata().getId() + "@" + c.getMetadata().getVersion().getFriendlyString());
            Collections.sort(mods);
            m.put("mods", mods);
            return m;
        });

        r.add("minecraft_get_current_screen", (a, mc) ->
            Collections.singletonMap("screen", mc.currentScreen == null ? null : mc.currentScreen.getClass().getName()));

        r.add("minecraft_get_connection_status", (a, mc) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("singleplayer", mc.isInSingleplayer());
            m.put("integratedServer", mc.getServer() != null);
            m.put("serverAddress", mc.getCurrentServerEntry() == null ? null : mc.getCurrentServerEntry().address);
            m.put("hasOpLevel2", mc.player != null && mc.player.hasPermissionLevel(2));
            return m;
        });

        r.add("minecraft_get_world_info", (a, mc) -> {
            ClientWorld w = world(mc);
            BlockPos spawn = w.getSpawnPos();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("dimension", w.getRegistryKey().getValue().toString());
            m.put("timeOfDay", w.getTimeOfDay());
            m.put("gameTime", w.getTime());
            m.put("raining", w.isRaining());
            m.put("thundering", w.isThundering());
            m.put("difficulty", w.getDifficulty().getName());
            m.put("spawn", Map.of("x", spawn.getX(), "y", spawn.getY(), "z", spawn.getZ()));
            m.put("gameMode", mc.interactionManager == null ? null : mc.interactionManager.getCurrentGameMode().getName());
            return m;
        });

        r.add("minecraft_get_block", (a, mc) -> {
            ClientWorld w = world(mc);
            BlockPos p = new BlockPos(intArg(a, "x"), intArg(a, "y"), intArg(a, "z"));
            if (!w.isChunkLoaded(p)) throw new ToolException("chunk_not_loaded", "Chunk at " + p.toShortString() + " is not loaded");
            BlockState s = w.getBlockState(p);
            Map<String, String> props = new LinkedHashMap<>();
            for (Map.Entry<Property<?>, Comparable<?>> e : s.getEntries().entrySet()) props.put(e.getKey().getName(), String.valueOf(e.getValue()));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("block", Registries.BLOCK.getId(s.getBlock()).toString());
            m.put("properties", props);
            m.put("hasBlockEntity", w.getBlockEntity(p) != null);
            return m;
        });

        r.add("minecraft_get_player_info", (a, mc) -> {
            ClientPlayerEntity p = player(mc);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getName().getString());
            m.put("uuid", p.getUuidAsString());
            m.put("position", Map.of("x", p.getX(), "y", p.getY(), "z", p.getZ()));
            m.put("yaw", p.getYaw());
            m.put("pitch", p.getPitch());
            m.put("health", p.getHealth());
            m.put("food", p.getHungerManager().getFoodLevel());
            m.put("xpLevel", p.experienceLevel);
            m.put("xpProgress", p.experienceProgress);
            m.put("dimension", p.getWorld().getRegistryKey().getValue().toString());
            return m;
        });

        r.add("minecraft_get_player_inventory", (a, mc) -> {
            ClientPlayerEntity p = player(mc);
            List<Map<String, Object>> slots = new ArrayList<>();
            for (int i = 0; i < p.getInventory().size(); i++) {
                ItemStack s = p.getInventory().getStack(i);
                if (s.isEmpty()) continue;
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("slot", i);
                e.put("item", Registries.ITEM.getId(s.getItem()).toString());
                e.put("count", s.getCount());
                e.put("name", s.getName().getString());
                slots.add(e);
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("selectedSlot", p.getInventory().selectedSlot);
            m.put("slots", slots);
            return m;
        });

        r.add("minecraft_list_entities", (a, mc) -> {
            ClientWorld w = world(mc);
            ClientPlayerEntity p = player(mc);
            double radius = a.has("radius") ? Math.min(128D, a.get("radius").getAsDouble()) : 32D;
            String type = a.has("type") ? a.get("type").getAsString() : null;
            List<Map<String, Object>> out = new ArrayList<>();
            for (Entity e : w.getEntities()) {
                if (e == p || e.squaredDistanceTo(p) > radius * radius) continue;
                String id = Registries.ENTITY_TYPE.getId(e.getType()).toString();
                if (type != null && !type.equals(id)) continue;
                out.add(describe(e, id, p));
                if (out.size() >= 200) break;
            }
            return Map.of("count", out.size(), "entities", out);
        });

        r.add("minecraft_get_entity_info", (a, mc) -> {
            ClientWorld w = world(mc);
            UUID uuid;
            try { uuid = UUID.fromString(a.get("uuid").getAsString()); }
            catch (Exception ex) { throw new ToolException("bad_args", "uuid invalid"); }
            for (Entity e : w.getEntities()) {
                if (e.getUuid().equals(uuid)) return describe(e, Registries.ENTITY_TYPE.getId(e.getType()).toString(), player(mc));
            }
            throw new ToolException("not_found", "No loaded entity with uuid " + uuid);
        });

        r.add("minecraft_get_chat_history", (a, mc) -> {
            int n = a.has("limit") ? Math.max(1, Math.min(100, a.get("limit").getAsInt())) : 30;
            return Map.of("lines", dev.bbsmcp.ChatLog.last(n));
        });

        r.add("minecraft_get_loaded_chunks", (a, mc) -> {
            ClientWorld w = world(mc);
            ClientPlayerEntity p = player(mc);
            int radius = a.has("radius") ? Math.max(1, Math.min(16, a.get("radius").getAsInt())) : 4;
            int pcx = p.getBlockX() >> 4, pcz = p.getBlockZ() >> 4;
            List<List<Integer>> loaded = new ArrayList<>();
            for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++)
                if (w.getChunkManager().isChunkLoaded(pcx + dx, pcz + dz)) loaded.add(List.of(pcx + dx, pcz + dz));
            return Map.of("center", List.of(pcx, pcz), "radius", radius, "loaded", loaded);
        });

        r.add("minecraft_send_chat", (a, mc) -> {
            String msg = a.get("message").getAsString();
            if (msg.startsWith("/")) throw new ToolException("bad_args", "Use minecraft_execute_command for commands");
            if (mc.getNetworkHandler() == null) throw new ToolException("no_connection", "Not connected");
            mc.getNetworkHandler().sendChatMessage(msg);
            return Map.of("sent", true);
        });

        r.add("minecraft_execute_command", (a, mc) -> {
            String cmd = a.get("command").getAsString().trim();
            checkCommandPolicy(cmd);
            return sendCommand(mc, cmd);
        });

        r.add("minecraft_scan_blocks", (a, mc) -> {
            ClientWorld w = world(mc);
            JsonObject f = a.getAsJsonObject("from"), t = a.getAsJsonObject("to");
            int x1 = Math.min(f.get("x").getAsInt(), t.get("x").getAsInt()), x2 = Math.max(f.get("x").getAsInt(), t.get("x").getAsInt());
            int y1 = Math.min(f.get("y").getAsInt(), t.get("y").getAsInt()), y2 = Math.max(f.get("y").getAsInt(), t.get("y").getAsInt());
            int z1 = Math.min(f.get("z").getAsInt(), t.get("z").getAsInt()), z2 = Math.max(f.get("z").getAsInt(), t.get("z").getAsInt());
            long volume = (long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1);
            if (volume > 32768) throw new ToolException("too_large", "Box has " + volume + " blocks; limit is 32768 per call");
            boolean includeAir = a.has("includeAir") && a.get("includeAir").getAsBoolean();
            Map<String, Integer> counts = new TreeMap<>();
            List<Map<String, Object>> blocks = new ArrayList<>();
            int unloaded = 0;
            BlockPos.Mutable m = new BlockPos.Mutable();
            for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
                m.set(x, y, z);
                if (!w.isChunkLoaded(m)) { unloaded++; continue; }
                BlockState s = w.getBlockState(m);
                if (s.isAir() && !includeAir) continue;
                String id = Registries.BLOCK.getId(s.getBlock()).toString();
                counts.merge(id, 1, Integer::sum);
                if (blocks.size() < 2000) blocks.add(Map.of("x", x, "y", y, "z", z, "block", id));
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("volume", volume);
            out.put("unloadedBlocks", unloaded);
            out.put("counts", counts);
            out.put("blocks", blocks);
            out.put("truncated", counts.values().stream().mapToInt(Integer::intValue).sum() > blocks.size());
            return out;
        });
        r.add("minecraft_set_time", (a, mc) -> sendCommand(mc, "time set " + a.get("time").getAsInt()));
        r.add("minecraft_set_weather", (a, mc) -> {
            String w = a.get("weather").getAsString();
            if (!Set.of("clear", "rain", "thunder").contains(w)) throw new ToolException("bad_args", "weather must be clear|rain|thunder");
            return sendCommand(mc, "weather " + w);
        });
    }

    private static final Set<String> MODIFY_ALLOWED = Set.of("fill", "setblock", "clone", "summon", "tp", "teleport", "give", "time", "weather",
        "gamemode", "effect", "enchant", "kill", "title", "say", "tellraw", "particle", "playsound", "xp", "experience", "difficulty",
        "spawnpoint", "setworldspawn", "clear", "item", "data", "scoreboard", "team", "tag", "forceload", "fillbiome", "place");
    private static final Set<String> ALWAYS_DENIED = Set.of("stop", "op", "deop", "ban", "ban-ip", "banlist", "pardon", "pardon-ip", "whitelist",
        "kick", "publish", "save-off", "save-on", "save-all", "reload", "debug", "perf", "jfr", "transfer");

    /** modify = building/gameplay allowlist; full = anything except server administration. Server permissions still apply on top. */
    private static void checkCommandPolicy(String cmd) throws ToolException {
        String first = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        first = first.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (first.startsWith("minecraft:")) first = first.substring(10);
        if (ALWAYS_DENIED.contains(first)) throw new ToolException("command_denied", "/" + first + " is never allowed through the bridge");
        if (dev.bbsmcp.BridgeService.INSTANCE.config().permission() != dev.bbsmcp.Permission.FULL && !MODIFY_ALLOWED.contains(first))
            throw new ToolException("command_denied", "/" + first + " is not allowed in 'modify' mode. Switch to 'full' in the MCP screen if you really need it.");
    }

    /** Goes through the normal command pipeline, so server permissions apply. Result text appears in chat. */
    private static Object sendCommand(MinecraftClient mc, String cmd) throws ToolException {
        String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        if (c.isBlank() || c.contains("\n") || c.contains("\r")) throw new ToolException("bad_args", "Invalid command");
        if (mc.getNetworkHandler() == null) throw new ToolException("no_connection", "Not connected");
        mc.getNetworkHandler().sendChatCommand(c);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sent", true);
        m.put("command", c);
        m.put("note", "Sent via the normal command system; success depends on the server's permission level and is not confirmed here.");
        return m;
    }

    private static Map<String, Object> describe(Entity e, String typeId, ClientPlayerEntity p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uuid", e.getUuidAsString());
        m.put("type", typeId);
        m.put("name", e.getName().getString());
        m.put("position", Map.of("x", e.getX(), "y", e.getY(), "z", e.getZ()));
        m.put("yaw", e.getYaw());
        m.put("pitch", e.getPitch());
        m.put("distance", Math.sqrt(e.squaredDistanceTo(p)));
        if (e instanceof net.minecraft.entity.LivingEntity le) m.put("health", le.getHealth());
        return m;
    }
}
