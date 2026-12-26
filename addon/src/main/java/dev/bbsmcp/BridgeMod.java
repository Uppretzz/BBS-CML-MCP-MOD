package dev.bbsmcp;

import dev.bbsmcp.gui.BridgeScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BridgeMod implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("bbs_mcp_bridge");

    @Override
    public void onInitializeClient() {
        try {
            BridgeService.INSTANCE.init();
        } catch (Throwable t) {
            LOG.error("BBS MCP Bridge failed to initialise; the game continues without it", t);
            return;
        }

        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.bbs_mcp_bridge.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "category.bbs_mcp_bridge"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.wasPressed()) mc.setScreen(new BridgeScreen(mc.currentScreen));
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
            dispatcher.register(ClientCommandManager.literal("bbsmcp").executes(ctx -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.send(() -> mc.setScreen(new BridgeScreen(null)));
                return 1;
            })));

        // Discoverable entry point: a small "MCP" button on the pause menu.
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof GameMenuScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("MCP"),
                    b -> mc.setScreen(new BridgeScreen(screen))).dimensions(6, 6, 40, 20).build());
            }
        });

        // Capture chat and system/command feedback so minecraft_get_chat_history can return it.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) ChatLog.add(message.getString()); });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, ts) -> ChatLog.add(message.getString()));

        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> BridgeService.INSTANCE.stop());

        if (BridgeService.INSTANCE.config().autoStart) BridgeService.INSTANCE.start();
    }
}
