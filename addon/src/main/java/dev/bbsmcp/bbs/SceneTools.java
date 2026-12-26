package dev.bbsmcp.bbs;

import dev.bbsmcp.ToolException;
import dev.bbsmcp.ToolRegistry;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.MinecraftClient;

import java.util.*;

/**
 * Tools that combine Minecraft and BBS. A BBS replay is NOT automatically a Minecraft entity: a live
 * ActorEntity exists only while BBS plays that replay on the integrated server. The link is found via
 * BBS 3.0 does not expose a public replay-to-ActorEntity mapping, so live links are reported as unknown.
 */
public final class SceneTools {
    private SceneTools() {}

    private static Double firstValue(KeyframeChannel<Double> ch) { return ch.isEmpty() ? null : ch.interpolate(0F); }

    /**
     * BBS 3.0 keeps replay-to-entity ownership inside ActionPlayer and no longer exposes
     * ActorEntity.getReplay(). The public API cannot verify a live replay/entity link,
     * so this tool reports "unknown" rather than guessing by model or position.
     */
    private static Map<String, Map<String, Object>> tryLive(MinecraftClient mc) {
        return null;
    }

    private static String defaultFilm(com.google.gson.JsonObject a) throws ToolException {
        if (a.has("film")) return a.get("film").getAsString();
        var d = BBSModClient.getDashboardIfCreated();
        var p = d == null ? null : d.getPanel(mchorse.bbs_mod.ui.film.UIFilmPanel.class);
        if (p != null && p.getData() != null) return p.getData().getId();
        throw new ToolException("no_film", "No film given and none is open in the BBS editor. Use bbs_list_projects.");
    }

    private static Map<String, Object> describe(Replay rp, Map<String, Map<String, Object>> live) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("uid", rp.uid.get());
        e.put("label", rp.getName());
        Form f = rp.form.get();
        e.put("formId", f == null ? null : f.getFormId());
        if (f instanceof ModelForm mf) e.put("model", mf.model.get());
        e.put("startPosition", Map.of("x", String.valueOf(firstValue(rp.keyframes.x)), "y", String.valueOf(firstValue(rp.keyframes.y)), "z", String.valueOf(firstValue(rp.keyframes.z))));
        if (live == null) { e.put("link", "unknown (BBS 3.0 public API has no replay/entity mapping)"); }
        else if (live.containsKey(rp.uid.get())) { e.put("link", "live"); e.put("entity", live.get(rp.uid.get())); }
        else e.put("link", "none");
        return e;
    }

    public static void register(ToolRegistry r) {
        r.add("scene_get_overview", (a, mc) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            if (mc.player != null) m.put("player", Map.of("x", mc.player.getX(), "y", mc.player.getY(), "z", mc.player.getZ(),
                "dimension", mc.player.getWorld().getRegistryKey().getValue().toString()));
            var d = BBSModClient.getDashboardIfCreated();
            var p = d == null ? null : d.getPanel(mchorse.bbs_mod.ui.film.UIFilmPanel.class);
            String open = p != null && p.getData() != null ? p.getData().getId() : null;
            m.put("filmOpenInEditor", open);
            try { m.put("films", new ArrayList<>(BBSMod.getFilms().getKeys())); } catch (Throwable t) { m.put("films", null); }
            Map<String, Map<String, Object>> live = tryLive(mc);
            m.put("liveActorEntities", live == null ? "unknown (BBS 3.0 public API has no replay/entity mapping)" : live.size());
            if (open != null) {
                BbsFilms.Ref ref = BbsFilms.open(open);
                BbsFilms.ensureReplayUids(ref);
                List<Map<String, Object>> reps = new ArrayList<>();
                for (Replay rp : ref.film.replays.getList()) reps.add(describe(rp, live));
                m.put("openFilmReplays", reps);
            }
            return m;
        });

        r.add("scene_list_actors", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(defaultFilm(a));
            BbsFilms.ensureReplayUids(ref);
            Film f = ref.film;
            Map<String, Map<String, Object>> live = tryLive(mc);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Replay rp : f.replays.getList()) out.add(describe(rp, live));
            return Map.of("actors", out);
        });

        r.add("scene_get_actor_entity_relationship", (a, mc) -> {
            Film f = BbsFilms.open(a.get("film").getAsString()).film;
            Replay rp = BbsFilms.replay(f, a.get("replay").getAsString());
            Map<String, Map<String, Object>> live = tryLive(mc);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("replay", rp.uid.get());
            if (live == null) { m.put("link", "unknown"); m.put("reason", "BBS 3.0 does not expose a public replay-to-ActorEntity mapping"); }
            else if (live.containsKey(rp.uid.get())) { m.put("link", "live"); m.put("entity", live.get(rp.uid.get())); }
            else { m.put("link", "unknown"); m.put("reason", "BBS 3.0 does not expose a public replay-to-ActorEntity mapping"); }
            return m;
        });

        r.add("scene_create_actor", (a, mc) -> {
            String model = a.get("model").getAsString();
            if (!BBSModClient.getModels().getAvailableKeys().contains(model))
                throw new ToolException("model_not_found", "No BBS model '" + model + "'. Use bbs_list_models.");
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = ref.film.replays.addReplay();
            rp.actor.set(true);
            rp.ensureUid();
            ModelForm form = new ModelForm();
            form.model.set(model);
            rp.form.set(form);
            if (a.has("label")) rp.label.set(a.get("label").getAsString());
            rp.keyframes.x.insert(0F, a.get("x").getAsDouble());
            rp.keyframes.y.insert(0F, a.get("y").getAsDouble());
            rp.keyframes.z.insert(0F, a.get("z").getAsDouble());
            if (a.has("yaw")) rp.keyframes.yaw.insert(0F, a.get("yaw").getAsDouble());
            BbsFilms.persist(ref);
            return Map.of("replay", rp.uid.get(), "model", model, "note", "Actor exists in the film timeline; it appears in the world when the film plays.");
        });

        r.add("scene_remove_actor", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = BbsFilms.replay(ref.film, a.get("replay").getAsString());
            ref.film.replays.remove(rp);
            BbsFilms.persist(ref);
            return Map.of("removed", true, "remaining", ref.film.replays.getList().size());
        });

        r.add("scene_set_actor_position", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = BbsFilms.replay(ref.film, a.get("replay").getAsString());
            float tick = a.has("tick") ? a.get("tick").getAsFloat() : 0F;
            rp.keyframes.x.insert(tick, a.get("x").getAsDouble());
            rp.keyframes.y.insert(tick, a.get("y").getAsDouble());
            rp.keyframes.z.insert(tick, a.get("z").getAsDouble());
            if (a.has("yaw")) rp.keyframes.yaw.insert(tick, a.get("yaw").getAsDouble());
            BbsFilms.persist(ref);
            return Map.of("tick", tick, "updated", true);
        });

        r.add("scene_set_camera_target", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            double tx = a.get("targetX").getAsDouble(), ty = a.get("targetY").getAsDouble(), tz = a.get("targetZ").getAsDouble();
            double dist = a.get("distance").getAsDouble();
            double az = Math.toRadians(a.has("azimuth") ? a.get("azimuth").getAsDouble() : 0D);
            double el = Math.toRadians(a.has("elevation") ? a.get("elevation").getAsDouble() : 10D);
            double cx = tx + Math.sin(az) * Math.cos(el) * dist;
            double cy = ty + Math.sin(el) * dist;
            double cz = tz + Math.cos(az) * Math.cos(el) * dist;
            Angle ang = Angle.angle(tx - cx, ty - cy, tz - cz);   // BBS' own look-at helper
            BbsWriteTools.addIdleClip(ref.film, a.get("tick").getAsInt(), a.get("duration").getAsInt(), null, cx, cy, cz, ang.yaw, ang.pitch, "mcp camera");
            BbsFilms.persist(ref);
            return Map.of("camera", Map.of("x", cx, "y", cy, "z", cz, "yaw", ang.yaw, "pitch", ang.pitch));
        });
    }
}
