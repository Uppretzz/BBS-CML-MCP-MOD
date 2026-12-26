package dev.bbsmcp.gui;

import dev.bbsmcp.BridgeService;
import dev.bbsmcp.Config;
import dev.bbsmcp.Permission;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Control panel: start/stop the MCP server, copy connection info, change permissions. */
public class BridgeScreen extends Screen {
    private final Screen parent;
    private final BridgeService svc = BridgeService.INSTANCE;
    private boolean showToken = false;
    private String notice = "";
    private long noticeUntil = 0;

    private ButtonWidget startStop, permBtn, autoBtn, showBtn;

    public BridgeScreen(Screen parent) {
        super(Text.literal("BBS Minecraft MCP Bridge"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int y = 44;
        startStop = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> toggleServer()).dimensions(cx - 110, y, 220, 20).build());
        y += 100;
        addDrawableChild(ButtonWidget.builder(Text.literal("Copy URL"), b -> copy(svc.url(), "URL copied")).dimensions(cx - 110, y, 106, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Copy token"), b -> copy(svc.config().token, "Token copied")).dimensions(cx + 4, y, 106, 20).build());
        y += 24;
        showBtn = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> showToken = !showToken).dimensions(cx - 110, y, 106, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("New token"), b -> { svc.regenerateToken(); say("New token generated. Update OpenCode."); }).dimensions(cx + 4, y, 106, 20).build());
        y += 24;
        addDrawableChild(ButtonWidget.builder(Text.literal("Copy OpenCode config"), b -> copy(openCodeConfig(), "OpenCode config copied")).dimensions(cx - 110, y, 220, 20).build());
        y += 24;
        permBtn = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> cyclePermission()).dimensions(cx - 110, y, 220, 20).build());
        y += 24;
        autoBtn = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> toggleAuto()).dimensions(cx - 110, y, 220, 20).build());
        y += 28;
        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close()).dimensions(cx - 50, y, 100, 20).build());
        refreshLabels();
    }

    private void refreshLabels() {
        startStop.setMessage(Text.literal(svc.isRunning() ? "§cStop MCP server" : "§aStart MCP server"));
        showBtn.setMessage(Text.literal(showToken ? "Hide token" : "Show token"));
        permBtn.setMessage(Text.literal("Permissions: " + svc.config().permissions + " (click to change)"));
        autoBtn.setMessage(Text.literal("Start automatically: " + (svc.config().autoStart ? "ON" : "OFF")));
    }

    private void toggleServer() {
        if (svc.isRunning()) { svc.stop(); say("Server stopped"); }
        else {
            String err = svc.start();
            say(err == null ? "Server started" : "Could not start: " + err);
        }
        refreshLabels();
    }

    private void cyclePermission() {
        Config c = svc.config();
        c.permissions = c.permission().next().id;
        c.save();
        refreshLabels();
    }

    private void toggleAuto() {
        svc.config().autoStart = !svc.config().autoStart;
        svc.config().save();
        refreshLabels();
    }

    private void copy(String text, String msg) {
        MinecraftClient.getInstance().keyboard.setClipboard(text);
        say(msg);
    }

    private void say(String s) { notice = s; noticeUntil = System.currentTimeMillis() + 4000; }

    private String openCodeConfig() {
        return "{\n  \"$schema\": \"https://opencode.ai/config.json\",\n  \"mcp\": {\n    \"servers\": {\n      \"minecraft\": {\n"
            + "        \"type\": \"remote\",\n        \"url\": \"" + svc.url() + "\",\n        \"oauth\": false,\n"
            + "        \"headers\": { \"Authorization\": \"Bearer " + svc.config().token + "\" }\n      }\n    }\n  }\n}\n";
    }

    private static String mask(String t) { return t.length() <= 8 ? "********" : t.substring(0, 4) + "…" + t.substring(t.length() - 4); }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx);
        int cx = width / 2;
        ctx.drawCenteredTextWithShadow(textRenderer, title, cx, 14, 0xFFFFFF);

        boolean run = svc.isRunning();
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(run ? "● RUNNING" : "● STOPPED"), cx, 28, run ? 0x55FF55 : 0xFF5555);

        MinecraftClient mc = MinecraftClient.getInstance();
        boolean bbs = FabricLoader.getInstance().isModLoaded("bbs");
        int y = 70;
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("URL: " + svc.url()), cx, y, 0xAAAAAA); y += 11;
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Token: " + (showToken ? svc.config().token : mask(svc.config().token))), cx, y, 0xAAAAAA); y += 11;
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("BBS CML: " + (bbs ? "detected" : "NOT installed (BBS tools off)")), cx, y, bbs ? 0x55FF55 : 0xFFAA00); y += 11;
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("World: " + (mc.world != null ? (mc.isInSingleplayer() ? "singleplayer" : "multiplayer") : "none")
            + "   Requests: " + svc.requestCount.get() + "   Last: " + svc.lastTool), cx, y, 0xAAAAAA); y += 11;
        if (!svc.lastError.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Error: " + svc.lastError), cx, y, 0xFF5555);

        if (System.currentTimeMillis() < noticeUntil)
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(notice), cx, height - 18, 0xFFFF55);
        else
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Tip: press F3+P so the game keeps running when you switch to OpenCode"), cx, height - 18, 0x777777);

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public void close() { MinecraftClient.getInstance().setScreen(parent); }
}
