package dev.bbsmcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

/** Persistent settings in config/bbs_mcp_bridge.json. The token is generated on first run. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public int port = 25599;
    public String token = "";
    /** read-only | modify | full */
    public String permissions = "modify";
    public boolean autoStart = false;

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("bbs_mcp_bridge.json"); }

    public static Config load() {
        Config c = null;
        try {
            if (Files.exists(path())) c = GSON.fromJson(Files.readString(path()), Config.class);
        } catch (Exception e) {
            BridgeMod.LOG.warn("Could not read config, using defaults", e);
        }
        if (c == null) c = new Config();
        if (c.token == null || c.token.length() < 16) c.token = newToken();
        if (c.port < 1024 || c.port > 65535) c.port = 25599;
        if (!c.permissions.equals("read-only") && !c.permissions.equals("modify") && !c.permissions.equals("full")) c.permissions = "modify";
        c.save();
        return c;
    }

    public void save() {
        try { Files.writeString(path(), GSON.toJson(this)); }
        catch (Exception e) { BridgeMod.LOG.warn("Could not save config", e); }
    }

    public static String newToken() {
        byte[] b = new byte[24];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public Permission permission() { return Permission.parse(permissions); }
}
