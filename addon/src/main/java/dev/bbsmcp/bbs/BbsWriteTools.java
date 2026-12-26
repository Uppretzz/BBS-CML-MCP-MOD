package dev.bbsmcp.bbs;

import dev.bbsmcp.ToolException;
import dev.bbsmcp.ToolRegistry;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.*;

/** BBS tools that change films. Each one persists the film before returning. */
public final class BbsWriteTools {
    private BbsWriteTools() {}

    @SuppressWarnings("unchecked")
    static KeyframeChannel<Double> doubleChannel(Replay rp, String name) throws ToolException {
        KeyframeChannel<?> ch = BbsFilms.channel(rp, name);
        if (ch.getFactory() != KeyframeFactories.DOUBLE)
            throw new ToolException("unsupported_channel", "Channel '" + name + "' is not numeric; only numeric channels (x, y, z, yaw, pitch, ...) can be edited");
        return (KeyframeChannel<Double>) ch;
    }

    static List<Clip> cameraClips(Film f) { return new ArrayList<>(f.camera.getClips(Clip.class)); }

    static Clip clipAt(Film f, int index) throws ToolException {
        List<Clip> clips = cameraClips(f);
        if (index < 0 || index >= clips.size()) throw new ToolException("not_found", "Clip index " + index + " out of range (0.." + (clips.size() - 1) + ")");
        return clips.get(index);
    }

    /** Shared with SceneTools. Returns the clip's index in bbs_get_camera order is not guaranteed; the clip title is set for lookup. */
    static void addIdleClip(Film f, int tick, int duration, Integer layer, double x, double y, double z, float yaw, float pitch, String title) {
        IdleClip clip = new IdleClip();
        clip.tick.set(tick);
        clip.duration.set(duration);
        clip.position.set(new Position((float) x, (float) y, (float) z, yaw, pitch));
        if (title != null) clip.title.set(title);
        clip.layer.set(layer != null ? layer : f.camera.findFreeLayer(clip));
        f.camera.addClip(clip);
    }

    public static void register(ToolRegistry r) {
        r.add("bbs_create_project", (a, mc) -> {
            String id = a.get("film").getAsString();
            BbsFilms.validateId(id);
            if (BBSMod.getFilms().exists(id)) throw new ToolException("already_exists", "Film " + id + " already exists");
            Film f = new Film();
            f.setId(id);
            if (!BBSMod.getFilms().save(id, f.toData().asMap())) throw new ToolException("save_failed", "Could not save " + id);
            return Map.of("film", id, "created", true);
        });

        r.add("bbs_save_project", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            BbsFilms.persist(ref);
            return Map.of("film", ref.id, "saved", true, "viaEditor", ref.panel != null);
        });

        r.add("bbs_add_keyframe", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = BbsFilms.replay(ref.film, a.get("replay").getAsString());
            KeyframeChannel<Double> ch = doubleChannel(rp, a.get("channel").getAsString());
            int index = ch.insert(a.get("tick").getAsFloat(), a.get("value").getAsDouble());
            BbsFilms.persist(ref);
            return Map.of("index", index, "keyframes", ch.getKeyframes().size());
        });

        r.add("bbs_delete_keyframe", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = BbsFilms.replay(ref.film, a.get("replay").getAsString());
            KeyframeChannel<?> ch = BbsFilms.channel(rp, a.get("channel").getAsString());
            int i = a.get("index").getAsInt();
            if (!ch.has(i)) throw new ToolException("not_found", "No keyframe at index " + i);
            ch.remove(i);
            BbsFilms.persist(ref);
            return Map.of("deleted", true, "remaining", ch.getKeyframes().size());
        });

        r.add("bbs_set_interpolation", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = BbsFilms.replay(ref.film, a.get("replay").getAsString());
            KeyframeChannel<?> ch = BbsFilms.channel(rp, a.get("channel").getAsString());
            int i = a.get("index").getAsInt();
            if (!ch.has(i)) throw new ToolException("not_found", "No keyframe at index " + i);
            String name = a.get("interpolation").getAsString();
            IInterp ip = Interpolations.MAP.get(name);
            if (ip == null) throw new ToolException("bad_interpolation", "Unknown interpolation. Valid: " + String.join(", ", Interpolations.MAP.keySet()));
            Keyframe<?> kf = ch.get(i);
            kf.getInterpolation().setInterp(ip);
            BbsFilms.persist(ref);
            return Map.of("index", i, "interpolation", name);
        });

        r.add("bbs_set_bone_transform", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Replay rp = BbsFilms.replay(ref.film, a.get("replay").getAsString());
            ModelForm mf = BbsTools.modelForm(rp);
            String bone = a.get("bone").getAsString();
            if (!BbsTools.model(mf.model.get()).getModel().getAllGroupKeys().contains(bone))
                throw new ToolException("unknown_bone", "Model '" + mf.model.get() + "' has no bone '" + bone + "' (see bbs_get_model_bones)");
            Pose pose = mf.pose.get().copy();
            PoseTransform t = pose.get(bone);
            if (a.has("translate")) { var v = a.getAsJsonArray("translate"); t.translate.set(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat()); }
            if (a.has("rotate")) {   // tool takes degrees; BBS stores radians
                var v = a.getAsJsonArray("rotate");
                t.rotate.set((float) Math.toRadians(v.get(0).getAsDouble()), (float) Math.toRadians(v.get(1).getAsDouble()), (float) Math.toRadians(v.get(2).getAsDouble()));
            }
            if (a.has("scale")) { var v = a.getAsJsonArray("scale"); t.scale.set(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat()); }
            mf.pose.set(pose);
            BbsFilms.persist(ref);
            return Map.of("bone", bone, "updated", true, "note", "Static pose of the form; it does not animate over time.");
        });

        r.add("bbs_create_camera_clip", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            addIdleClip(ref.film, a.get("tick").getAsInt(), a.get("duration").getAsInt(), a.has("layer") ? a.get("layer").getAsInt() : null,
                a.get("x").getAsDouble(), a.get("y").getAsDouble(), a.get("z").getAsDouble(),
                a.has("yaw") ? a.get("yaw").getAsFloat() : 0F, a.has("pitch") ? a.get("pitch").getAsFloat() : 0F, null);
            BbsFilms.persist(ref);
            return Map.of("created", true, "cameraClips", ref.film.camera.getClips(Clip.class).size());
        });

        r.add("bbs_delete_clip", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            ref.film.camera.remove(clipAt(ref.film, a.get("index").getAsInt()));
            BbsFilms.persist(ref);
            return Map.of("deleted", true, "cameraClips", ref.film.camera.getClips(Clip.class).size());
        });

        r.add("bbs_set_clip_duration", (a, mc) -> {
            BbsFilms.Ref ref = BbsFilms.open(a.get("film").getAsString());
            Clip c = clipAt(ref.film, a.get("index").getAsInt());
            c.duration.set(a.get("duration").getAsInt());
            BbsFilms.persist(ref);
            return Map.of("duration", c.duration.get());
        });
    }
}
