package dev.bbsmcp;

import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;

/** A tool body. Always invoked on the Minecraft client thread. */
@FunctionalInterface
public interface Tool {
    Object run(JsonObject args, MinecraftClient mc) throws ToolException;
}
