package dev.bbsmcp.tools;

import dev.bbsmcp.ToolException;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Runs world-changing work on the integrated server thread. Never bypasses the player's permission level. */
public final class ServerOps {
    private ServerOps() {}

    @FunctionalInterface
    public interface Op {
        Object run(MinecraftServer server, ServerPlayerEntity player, ServerWorld world) throws Exception;
    }

    public static CompletableFuture<Object> run(MinecraftClient mc, Op op) throws ToolException {
        if (mc.player == null || mc.world == null) throw new ToolException("no_world", "No world is loaded");
        if (!mc.player.hasPermissionLevel(2))
            throw new ToolException("permission_denied", "Your player lacks permission (enable cheats for this world or be OP).");
        MinecraftServer server = mc.getServer();
        if (server == null)
            throw new ToolException("server_authority_required",
                "This needs the integrated server (singleplayer). On a multiplayer server use minecraft_execute_command; server permissions apply.");
        UUID id = mc.player.getUuid();
        CompletableFuture<Object> f = new CompletableFuture<>();
        server.execute(() -> {
            try {
                ServerPlayerEntity sp = server.getPlayerManager().getPlayer(id);
                if (sp == null) throw new ToolException("no_player", "Server-side player not found");
                f.complete(op.run(server, sp, sp.getServerWorld()));
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f;
    }

    /** Read-only access to the integrated server thread (no permission level needed). Null server => ToolException. */
    public static CompletableFuture<Object> read(MinecraftClient mc, Op op) throws ToolException {
        MinecraftServer server = mc.getServer();
        if (server == null) throw new ToolException("server_authority_required", "Needs the integrated server (singleplayer)");
        UUID id = mc.player == null ? null : mc.player.getUuid();
        CompletableFuture<Object> f = new CompletableFuture<>();
        server.execute(() -> {
            try {
                ServerPlayerEntity sp = id == null ? null : server.getPlayerManager().getPlayer(id);
                f.complete(op.run(server, sp, sp == null ? null : sp.getServerWorld()));
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        return f;
    }
}
