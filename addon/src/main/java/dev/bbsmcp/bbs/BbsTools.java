package dev.bbsmcp.bbs;

import com.google.gson.JsonObject;
import dev.bbsmcp.ToolException;
import dev.bbsmcp.ToolRegistry;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import net.fabricmc.loader.api.FabricLoader;

import java.util.*;

/**
 * Read-only BBS tools. Checked against BBS CML 3.0 branch 1.20.1.
 * BBS terms: film = project, replay = actor timeline, form = visual (model, mob, block...).
 * Only loaded when the "bbs" mod is present.
 */
public final class BbsTools {
    private BbsTools() {}

    static ModelInstance model(String id) throws ToolException {
        ModelInstance inst = BBSModClient.getModels().getModel(id);
        if (inst == null || inst.getModel() == null)
            throw new ToolException("not_found_or_loading", "Model '" + id + "' is missing or still loading; check bbs_list_models and retry");
        return inst;
    }

    static List<Double> vec(org.joml.Vector3f v, boolean degrees) {
        double k = degrees ? 180D / Math.PI : 1D;
        return List.of(v.x * k, v.y * k, v.z * k);
    }

    static ModelForm modelForm(Replay rp) throws ToolException {
        Form f = rp.form.get();
        if (f instanceof ModelForm mf) return mf;
        throw new ToolException("not_a_model_form", "This replay's form is " + (f == null ? "empty" : f.getFormId()) + ", not a BBS model form");
    }

    public static void register(ToolRegistry r) {
        r.add("bbs_status", (a, mc) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("version", FabricLoader.getInstance().getModContainer("bbs").get().getMetadata().getVersion().getFriendlyString());
            m.put("cml", true);
            Collection<String> keys = null;
            try { keys = BBSMod.getFilms().getKeys(); } catch (Throwable ignored) {}
            m.put("filmCount", keys == null ? null : keys.size());
            mchorse.bbs_mod.ui.dashboard.UIDashboard d = BBSModClient.getDashboardIfCreated();
            String open = null;
            if (d != null) {
                var p = d.getPanel(mchorse.bbs_mod.ui.film.UIFilmPanel.class);
                if (p != null && p.getData() != null) open = p.getData().getId();
            }
            m.put("filmOpenInEditor", open);
            return m;
        });

        r.add("bbs_list_models", (a, mc) -> Map.of("models", BBSModClient.getModels().getAvailableKeys()));

        r.add("bbs_get_model_bones", (a, mc) -> {
            String id = a.get("model").getAsString();
            IModel model = model(id).getModel();
            List<Map<String, Object>> bones = new ArrayList<>();
            for (String key : model.getGroupKeysInHierarchyOrder()) {
                Map<String, Object> b = new LinkedHashMap<>();
                b.put("key", key);
                b.put("parent", model.getParentGroupKey(key));
                bones.add(b);
            }
            return Map.of("model", id, "count", bones.size(), "bones", bones);
        });

        r.add("bbs_get_model_info", (a, mc) -> {
            String id = a.get("model").getAsString();
            ModelInstance inst = model(id);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("model", id);
            m.put("bones", inst.getModel().getAllGroupKeys().size());
            m.put("animations", inst.getAnimations() == null ? 0 : inst.getAnimations().animations.size());
            return m;
        });

        r.add("bbs_list_animations", (a, mc) -> {
            ModelInstance inst = model(a.get("model").getAsString());
            List<String> names = new ArrayList<>();
            if (inst.getAnimations() != null) names.addAll(inst.getAnimations().animations.keySet());
            Collections.sort(names);
            return Map.of("model", a.get("model").getAsString(), "animations", names);
        });

        r.add("bbs_list_projects", (a, mc) -> {
            try { return Map.of("films", new ArrayList<>(BBSMod.getFilms().getKeys())); }
            catch (Throwable t) { throw new ToolException("film_manager_unavailable", String.valueOf(t)); }
        });

        r.add("bbs_get_project", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Film f = ref.film;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("film", ref.id);
            m.put("openInEditor", ref.panel != null);
            m.put("replays", f.replays.getList().size());
            m.put("cameraClips", f.camera.getClips(Clip.class).size());
            m.put("cameraDurationTicks", f.camera.calculateDuration());
            return m;
        });

        r.add("bbs_list_replays", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            BbsFilms.ensureReplayUids(ref);
            Film f = ref.film;
            List<Map<String, Object>> out = new ArrayList<>();
            for (Replay rp : f.replays.getList()) {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("uid", rp.uid.get());
                e.put("label", rp.getName());
                e.put("isGroup", rp.isGroup.get());
                Form form = rp.form.get();
                e.put("formId", form == null ? null : form.getFormId());
                if (form instanceof ModelForm mf) e.put("model", mf.model.get());
                out.add(e);
            }
            return Map.of("replays", out);
        });

        r.add("bbs_get_keyframes", (a, mc) -> {
            Replay rp = BbsFilms.replay(BbsFilms.open(a.get("film").getAsString()).film, a.get("replay").getAsString());
            KeyframeChannel<?> ch = BbsFilms.channel(rp, a.get("channel").getAsString());
            List<Map<String, Object>> out = new ArrayList<>();
            int i = 0;
            for (Keyframe<?> kf : ch.getKeyframes()) {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("index", i++);
                e.put("tick", kf.getTick());
                e.put("value", String.valueOf(kf.getValue()));
                e.put("interpolation", kf.getInterpolation().getKey());
                out.add(e);
            }
            return Map.of("channel", a.get("channel").getAsString(), "keyframes", out);
        });

        r.add("bbs_get_bone_transform", (a, mc) -> {
            Replay rp = BbsFilms.replay(BbsFilms.open(a.get("film").getAsString()).film, a.get("replay").getAsString());
            ModelForm mf = modelForm(rp);
            String bone = a.get("bone").getAsString();
            PoseTransform t = mf.pose.get().transforms.get(bone);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bone", bone);
            m.put("hasOverride", t != null);
            PoseTransform use = t != null ? t : new PoseTransform();
            m.put("translate", vec(use.translate, false));
            m.put("rotateDegrees", vec(use.rotate, true));
            m.put("scale", vec(use.scale, false));
            return m;
        });

        r.add("bbs_get_camera", (a, mc) -> {
            Film f = BbsFilms.open(a.get("film").getAsString()).film;
            List<Map<String, Object>> out = new ArrayList<>();
            int i = 0;
            for (Clip c : f.camera.getClips(Clip.class)) {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("index", i++);
                e.put("type", String.valueOf(BBSMod.getFactoryCameraClips().getType(c)));
                e.put("tick", c.tick.get());
                e.put("duration", c.duration.get());
                e.put("layer", c.layer.get());
                e.put("title", c.title.get());
                e.put("enabled", c.enabled.get());
                out.add(e);
            }
            return Map.of("clips", out, "totalDurationTicks", f.camera.calculateDuration());
        });
    }
}
