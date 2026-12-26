package dev.bbsmcp.tools;

import com.google.gson.JsonObject;
import dev.bbsmcp.ToolException;
import dev.bbsmcp.ToolRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.*;

/** Tools that change the world. Singleplayer (integrated server) + cheats/OP only; limits are enforced here. */
public final class MinecraftWriteTools {
    private static final long CONFIRM_ABOVE = 4096;
    private static final long HARD_CAP = 100_000;

    private MinecraftWriteTools() {}

    private static Identifier id(String s) throws ToolException {
        Identifier i = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
        if (i == null) throw new ToolException("bad_args", "Invalid identifier: " + s);
        return i;
    }

    private static Block block(String s) throws ToolException {
        Identifier i = id(s);
        return Registries.BLOCK.getOrEmpty(i).orElseThrow(() -> new ToolException("unknown_block", "No block " + i));
    }

    private static <T extends Comparable<T>> BlockState withProp(BlockState st, Property<T> p, String v) throws ToolException {
        Optional<T> val = p.parse(v);
        if (val.isEmpty()) throw new ToolException("bad_property", "Invalid value '" + v + "' for " + p.getName());
        return st.with(p, val.get());
    }

    private static BlockState state(String blockId, JsonObject props) throws ToolException {
        BlockState st = block(blockId).getDefaultState();
        if (props != null) {
            for (Map.Entry<String, com.google.gson.JsonElement> e : props.entrySet()) {
                Property<?> found = null;
                for (Property<?> p : st.getBlock().getStateManager().getProperties()) if (p.getName().equals(e.getKey())) found = p;
                if (found == null) throw new ToolException("bad_property", blockId + " has no property " + e.getKey());
                st = withProp(st, found, e.getValue().getAsString());
            }
        }
        return st;
    }

    private static BlockPos pos(JsonObject o) { return new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()); }

    private static boolean confirmed(JsonObject a) { return a.has("confirm") && a.get("confirm").getAsBoolean(); }

    /** fill / replace share this. filter == null means "everything". */
    private static Object fill(JsonObject a, ServerWorld w, Block filter, BlockState target) throws ToolException {
        BlockPos p1 = pos(a.getAsJsonObject("from")), p2 = pos(a.getAsJsonObject("to"));
        int x1 = Math.min(p1.getX(), p2.getX()), x2 = Math.max(p1.getX(), p2.getX());
        int y1 = Math.min(p1.getY(), p2.getY()), y2 = Math.max(p1.getY(), p2.getY());
        int z1 = Math.min(p1.getZ(), p2.getZ()), z2 = Math.max(p1.getZ(), p2.getZ());
        long volume = (long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1);
        if (volume > HARD_CAP) throw new ToolException("too_large", "Volume " + volume + " exceeds the hard cap of " + HARD_CAP);
        if (volume > CONFIRM_ABOVE && !confirmed(a))
            throw new ToolException("confirmation_required", "Volume " + volume + " > " + CONFIRM_ABOVE + ". Ask the user, then repeat with confirm=true.");

        for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) for (int cz = z1 >> 4; cz <= z2 >> 4; cz++)
            if (!w.getChunkManager().isChunkLoaded(cx, cz))
                throw new ToolException("chunk_not_loaded", "Chunk " + cx + "," + cz + " is not loaded; nothing was changed");
        if (!w.isInBuildLimit(new BlockPos(x1, y1, z1)) || !w.isInBuildLimit(new BlockPos(x2, y2, z2)))
            throw new ToolException("out_of_world", "Region leaves the build height limits; nothing was changed");

        int changed = 0;
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
            m.set(x, y, z);
            BlockState cur = w.getBlockState(m);
            if (filter != null && cur.getBlock() != filter) continue;
            if (cur == target) continue;
            if (w.setBlockState(m, target, Block.NOTIFY_LISTENERS)) changed++;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("volume", volume);
        out.put("changed", changed);
        return out;
    }

    public static void register(ToolRegistry r) {
        r.add("minecraft_set_block", (a, mc) -> {
            BlockState st = state(a.get("block").getAsString(), a.has("properties") ? a.getAsJsonObject("properties") : null);
            BlockPos p = new BlockPos(a.get("x").getAsInt(), a.get("y").getAsInt(), a.get("z").getAsInt());
            return ServerOps.run(mc, (server, sp, w) -> {
                if (!w.isInBuildLimit(p)) throw new ToolException("out_of_world", "Position outside build limits");
                if (!w.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) throw new ToolException("chunk_not_loaded", "Chunk not loaded");
                boolean changed = w.setBlockState(p, st, Block.NOTIFY_ALL);
                return Map.of("changed", changed, "now", Registries.BLOCK.getId(w.getBlockState(p).getBlock()).toString());
            });
        });

        r.add("minecraft_break_block", (a, mc) -> {
            BlockPos p = new BlockPos(a.get("x").getAsInt(), a.get("y").getAsInt(), a.get("z").getAsInt());
            return ServerOps.run(mc, (server, sp, w) -> {
                if (!w.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) throw new ToolException("chunk_not_loaded", "Chunk not loaded");
                BlockState before = w.getBlockState(p);
                if (before.isAir()) return Map.of("broken", false, "reason", "already air");
                if (before.getHardness(w, p) < 0) throw new ToolException("unbreakable", "Block is unbreakable");
                return Map.of("broken", w.breakBlock(p, true), "was", Registries.BLOCK.getId(before.getBlock()).toString());
            });
        });

        r.add("minecraft_fill_region", (a, mc) -> {
            BlockState target = state(a.get("block").getAsString(), null);
            return ServerOps.run(mc, (server, sp, w) -> fill(a, w, null, target));
        });

        r.add("minecraft_replace_blocks", (a, mc) -> {
            Block filter = block(a.get("replace").getAsString());
            BlockState target = state(a.get("block").getAsString(), null);
            return ServerOps.run(mc, (server, sp, w) -> fill(a, w, filter, target));
        });

        r.add("minecraft_spawn_entity", (a, mc) -> {
            Identifier tid = id(a.get("type").getAsString());
            EntityType<?> type = Registries.ENTITY_TYPE.getOrEmpty(tid).orElseThrow(() -> new ToolException("unknown_entity", "No entity type " + tid));
            if (!type.isSummonable()) throw new ToolException("not_summonable", tid + " cannot be spawned");
            double x = a.get("x").getAsDouble(), y = a.get("y").getAsDouble(), z = a.get("z").getAsDouble();
            String custom = a.has("customName") ? a.get("customName").getAsString() : null;
            return ServerOps.run(mc, (server, sp, w) -> {
                BlockPos bp = BlockPos.ofFloored(x, y, z);
                if (!w.getChunkManager().isChunkLoaded(bp.getX() >> 4, bp.getZ() >> 4)) throw new ToolException("chunk_not_loaded", "Chunk not loaded");
                Entity e = type.create(w);
                if (e == null) throw new ToolException("spawn_failed", "Could not create " + tid);
                e.refreshPositionAndAngles(x, y, z, 0F, 0F);
                if (e instanceof MobEntity mob) mob.initialize(w, w.getLocalDifficulty(bp), SpawnReason.COMMAND, null, null);
                if (custom != null && !custom.isBlank()) e.setCustomName(Text.literal(custom));
                if (!w.spawnEntity(e)) throw new ToolException("spawn_failed", "World refused to spawn " + tid);
                return Map.of("uuid", e.getUuidAsString(), "type", tid.toString());
            });
        });

        r.add("minecraft_remove_entity", (a, mc) -> {
            UUID u;
            try { u = UUID.fromString(a.get("uuid").getAsString()); } catch (Exception ex) { throw new ToolException("bad_args", "uuid invalid"); }
            return ServerOps.run(mc, (server, sp, w) -> {
                for (ServerWorld sw : server.getWorlds()) {
                    Entity e = sw.getEntity(u);
                    if (e == null) continue;
                    if (e instanceof PlayerEntity) throw new ToolException("forbidden", "Players cannot be removed");
                    e.discard();
                    return Map.of("removed", true, "type", Registries.ENTITY_TYPE.getId(e.getType()).toString());
                }
                throw new ToolException("not_found", "No entity with uuid " + u);
            });
        });

        r.add("minecraft_set_player_position", (a, mc) -> {
            double x = a.get("x").getAsDouble(), y = a.get("y").getAsDouble(), z = a.get("z").getAsDouble();
            return ServerOps.run(mc, (server, sp, w) -> {
                float yaw = a.has("yaw") ? a.get("yaw").getAsFloat() : sp.getYaw();
                float pitch = a.has("pitch") ? a.get("pitch").getAsFloat() : sp.getPitch();
                sp.teleport(w, x, y, z, yaw, pitch);
                return Map.of("x", x, "y", y, "z", z);
            });
        });

        r.add("minecraft_give_item", (a, mc) -> {
            Identifier iid = id(a.get("item").getAsString());
            Item item = Registries.ITEM.getOrEmpty(iid).orElseThrow(() -> new ToolException("unknown_item", "No item " + iid));
            int count = a.has("count") ? a.get("count").getAsInt() : 1;
            return ServerOps.run(mc, (server, sp, w) -> {
                ItemStack st = new ItemStack(item, count);
                int total = st.getCount();
                if (!sp.getInventory().insertStack(st) || !st.isEmpty()) sp.dropItem(st, false);
                return Map.of("given", total, "item", iid.toString());
            });
        });
    }
}
