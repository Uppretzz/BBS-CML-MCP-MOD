package dev.bbsmcp.bbs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.bbsmcp.ToolException;
import dev.bbsmcp.ToolRegistry;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.MapFactory;
import net.fabricmc.loader.api.FabricLoader;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Broad, typed BBS control built on BBS's own ValueGroup and clip-factory APIs.
 * This deliberately does not invoke arbitrary Java methods or use reflective writes.
 */
public final class BbsUniversalTools {
    private static final int MAX_CLIP_DURATION_TICKS = 1_000_000;
    private static final int DEFAULT_MAX_DEPTH = 6;
    private static final int DEFAULT_MAX_NODES = 600;
    private static final int MAX_DEPTH = 10;
    private static final int MAX_NODES = 2000;
    private static final int MAX_JSON_DEPTH = 16;
    private static final int MAX_JSON_NODES = 4000;

    private BbsUniversalTools() {}

    private static final class Target {
        final String scope;
        final Film film;
        final Replay replay;
        final Settings settings;
        final BaseValueGroup root;
        final BbsFilms.Ref filmRef;

        Target(String scope, Film film, Replay replay, Settings settings, BaseValueGroup root, BbsFilms.Ref filmRef) {
            this.scope = scope;
            this.film = film;
            this.replay = replay;
            this.settings = settings;
            this.root = root;
            this.filmRef = filmRef;
        }
    }

    public static void register(ToolRegistry r) {
        r.add("bbs_get_api_capabilities", (a, mc) -> capabilities());
        r.add("bbs_get_editor_context", (a, mc) -> editorContext());
        r.add("bbs_list_settings_modules", (a, mc) -> listSettingsModules());
        r.add("bbs_list_clip_types", (a, mc) -> listClipTypes(a));
        r.add("bbs_inspect_value_tree", (a, mc) -> inspectValueTree(a));
        r.add("bbs_set_value", (a, mc) -> setValue(a));
        r.add("bbs_create_clip", (a, mc) -> createClip(a));
        r.add("bbs_remove_clip", (a, mc) -> removeClip(a));
    }

    private static Object capabilities() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("modId", "bbs");
        out.put("cml", true);
        out.put("version", FabricLoader.getInstance().getModContainer("bbs")
            .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("unknown"));
        out.put("controlModel", "BBS native ValueGroup / ValueList / clip factories");
        out.put("safeValueScopes", List.of("film", "replay", "settings"));
        out.put("clipTracks", List.of("camera", "pov", "action"));
        out.put("clipTypes", Map.of(
            "camera", factoryInfo(BBSMod.getFactoryCameraClips()),
            "pov", factoryInfo(BBSMod.getFactoryPovClips()),
            "action", factoryInfo(BBSMod.getFactoryActionClips())
        ));
        out.put("formTypes", new ArrayList<>(BBSMod.getForms().getStringKeys()));
        out.put("modelKeys", new ArrayList<>(BBSModClient.getModels().getAvailableKeys()));
        out.put("settingsModules", new ArrayList<>(BBSMod.getSettings().modules.keySet()));
        out.put("interpolations", new ArrayList<>(mchorse.bbs_mod.utils.interps.Interpolations.MAP.keySet()));
        out.put("limitations", List.of(
            "Writes target typed BBS values only; structural lists are changed through dedicated actions.",
            "Clip creation uses BBS-registered factories, including types registered by compatible BBS addons.",
            "No arbitrary Java method execution or raw reflection-based mutation is exposed."
        ));
        return out;
    }

    private static Map<String, Object> factoryInfo(MapFactory<Clip, ClipFactoryData> factory) {
        Map<String, Object> types = new LinkedHashMap<>();
        for (String key : factory.getStringKeys()) {
            Class<? extends Clip> clazz = factory.getTypeClass(key);
            types.put(key, clazz == null ? "unknown" : clazz.getName());
        }
        return types;
    }

    private static Object editorContext() {
        Map<String, Object> out = new LinkedHashMap<>();
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        out.put("dashboardOpen", dashboard != null);
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
        out.put("filmEditorOpen", panel != null && panel.getData() != null);
        out.put("activeFilm", panel == null || panel.getData() == null ? null : panel.getData().getId());
        out.put("knownFilmIds", new ArrayList<>(BBSMod.getFilms().getKeys()));
        out.put("modelKeys", new ArrayList<>(BBSModClient.getModels().getAvailableKeys()));
        out.put("settingsModules", new ArrayList<>(BBSMod.getSettings().modules.keySet()));
        return out;
    }

    private static Object listSettingsModules() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, Settings> entry : BBSMod.getSettings().modules.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("module", entry.getKey());
            item.put("categories", new ArrayList<>(entry.getValue().categories.keySet()));
            result.add(item);
        }
        return Map.of("modules", result);
    }

    private static Object listClipTypes(JsonObject args) throws ToolException {
        String track = args.has("track") ? args.get("track").getAsString() : "all";
        Map<String, Object> result = new LinkedHashMap<>();
        if (track.equals("all") || track.equals("camera")) result.put("camera", factoryInfo(BBSMod.getFactoryCameraClips()));
        if (track.equals("all") || track.equals("pov") || track.equals("screen")) result.put("pov", factoryInfo(BBSMod.getFactoryPovClips()));
        if (track.equals("all") || track.equals("action")) result.put("action", factoryInfo(BBSMod.getFactoryActionClips()));
        if (!track.equals("all") && !track.equals("camera") && !track.equals("pov") && !track.equals("screen") && !track.equals("action")) {
            throw new ToolException("bad_args", "track must be camera, pov (legacy alias: screen), action, or all");
        }
        return result;
    }

    private static Object inspectValueTree(JsonObject args) throws ToolException {
        Target target = resolveTarget(args);
        String path = args.has("path") ? args.get("path").getAsString() : "";
        BaseValue start = resolvePath(target.root, path);
        int depth = args.has("maxDepth") ? args.get("maxDepth").getAsInt() : DEFAULT_MAX_DEPTH;
        int nodes = args.has("maxNodes") ? args.get("maxNodes").getAsInt() : DEFAULT_MAX_NODES;
        depth = Math.max(1, Math.min(MAX_DEPTH, depth));
        nodes = Math.max(10, Math.min(MAX_NODES, nodes));
        int[] budget = new int[] { nodes };
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scope", target.scope);
        result.put("film", target.filmRef == null ? null : target.filmRef.id);
        result.put("module", target.settings == null ? null : target.settings.getId());
        result.put("path", path);
        result.put("tree", inspectNode(start, 0, depth, budget));
        result.put("nodeBudgetRemaining", Math.max(0, budget[0]));
        result.put("truncated", budget[0] <= 0);
        return result;
    }

    private static Object inspectNode(BaseValue value, int depth, int maxDepth, int[] budget) {
        if (budget[0]-- <= 0) return Map.of("truncated", true);
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("id", value.getId());
        node.put("javaType", value.getClass().getSimpleName());
        node.put("path", String.join(".", value.getPathSegments()));
        if (value instanceof BaseValueGroup group) {
            node.put("kind", "group");
            node.put("childCount", group.getAll().size());
            if (depth >= maxDepth) {
                node.put("childrenOmitted", true);
                return node;
            }
            List<Object> children = new ArrayList<>();
            for (BaseValue child : group.getAll()) {
                if (budget[0] <= 0) break;
                children.add(inspectNode(child, depth + 1, maxDepth, budget));
            }
            node.put("children", children);
            if (children.size() < group.getAll().size()) node.put("truncated", true);
        } else {
            node.put("kind", "value");
            try {
                Object raw = value instanceof BaseValueBasic<?> basic ? basic.get() : null;
                if (raw instanceof String || raw instanceof Boolean || raw instanceof Number) node.put("value", raw);
                else node.put("value", toPlain(value.toData(), 0, new int[] { 200 }));
            } catch (Throwable t) {
                node.put("valueUnavailable", t.getClass().getSimpleName());
            }
        }
        return node;
    }

    private static Object setValue(JsonObject args) throws ToolException {
        Target target = resolveTarget(args);
        String path = requiredString(args, "path");
        BaseValue value = resolvePath(target.root, path);
        if (!(value instanceof BaseValueBasic<?>)) {
            throw new ToolException("unsupported_value", "Only typed leaf values can be changed with bbs_set_value. Use dedicated tools for groups, lists, clips, and actors.");
        }
        if (!args.has("value") || args.get("value").isJsonNull()) {
            throw new ToolException("bad_args", "value is required and cannot be null");
        }
        BaseType next = fromJson(args.get("value"), 0, new int[] { MAX_JSON_NODES });
        BaseType before;
        try { before = value.toData(); }
        catch (Throwable t) { throw new ToolException("unsupported_value", "Current value cannot be serialized safely"); }
        if (before == null || !compatibleTypes(before, next)) {
            throw new ToolException("type_mismatch", "New value type must match the existing BBS value type (numeric types may convert between numeric formats)");
        }

        final BaseType backup = before.copy();
        try {
            BaseValue.edit(value, v -> v.fromData(next));
            persistTarget(target);
        } catch (Throwable t) {
            // Roll back in-memory state if a value callback or persistence operation fails.
            try {
                BaseValue.edit(value, v -> v.fromData(backup.copy()));
                persistTarget(target);
            } catch (Throwable rollbackError) {
                t.addSuppressed(rollbackError);
            }
            throw new ToolException("save_failed", "BBS value update failed and rollback was attempted: " + t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()));
        }
        return Map.of("updated", true, "scope", target.scope, "path", path, "javaType", value.getClass().getSimpleName(), "value", toPlain(value.toData(), 0, new int[] { 200 }));
    }

    private static void persistTarget(Target target) throws ToolException {
        if (target.settings != null) target.settings.save();
        else BbsFilms.persist(target.filmRef);
    }

    private static boolean compatibleTypes(BaseType oldValue, BaseType newValue) {
        if (oldValue instanceof NumericType) return newValue instanceof NumericType;
        if (oldValue instanceof MapType) return newValue instanceof MapType;
        if (oldValue instanceof ListType) return newValue instanceof ListType;
        if (oldValue instanceof StringType) return newValue instanceof StringType;
        return oldValue.getTypeId() == newValue.getTypeId();
    }

    private static Object createClip(JsonObject args) throws ToolException {
        String filmId = requiredString(args, "film");
        String track = requiredString(args, "track");
        String type = requiredString(args, "type");
        int tick = args.get("tick").getAsInt();
        int duration = args.get("duration").getAsInt();
        if (tick < 0) throw new ToolException("bad_args", "tick must be >= 0");
        if (duration < 1 || duration > MAX_CLIP_DURATION_TICKS) throw new ToolException("bad_args", "duration must be between 1 and " + MAX_CLIP_DURATION_TICKS + " ticks");

        BbsFilms.Ref ref = BbsFilms.open(filmId);
        MapFactory<Clip, ClipFactoryData> factory;
        Clips destination;
        Replay replay = null;
        if (track.equals("camera")) {
            factory = BBSMod.getFactoryCameraClips();
            destination = ref.film.camera;
        } else if (track.equals("pov") || track.equals("screen")) {
            if (!args.has("replay")) throw new ToolException("bad_args", "replay is required for track=pov");
            replay = BbsFilms.replay(ref.film, args.get("replay").getAsString());
            factory = BBSMod.getFactoryPovClips();
            destination = replay.pov.actions;
        } else if (track.equals("action")) {
            if (!args.has("replay")) throw new ToolException("bad_args", "replay is required for track=action");
            replay = BbsFilms.replay(ref.film, args.get("replay").getAsString());
            factory = BBSMod.getFactoryActionClips();
            destination = replay.actions;
        } else {
            throw new ToolException("bad_args", "track must be camera, screen, or action");
        }

        String key = type.contains(":") ? type : "bbs:" + type;
        if (factory.getTypeClass(key) == null) {
            throw new ToolException("unknown_clip_type", "Unknown " + track + " clip type '" + key + "'. Call bbs_list_clip_types first.");
        }

        final Clip clip;
        try {
            clip = factory.create(Link.create(key));
            if (args.has("properties") && args.get("properties").isJsonObject()) {
                BaseType properties = fromJson(args.get("properties"), 0, new int[] { MAX_JSON_NODES });
                if (!(properties instanceof MapType)) throw new ToolException("bad_args", "properties must be a JSON object");
                clip.fromData(properties);
            }
            clip.tick.set(tick);
            clip.duration.set(duration);
            int layer = args.has("layer") ? args.get("layer").getAsInt() : destination.findFreeLayer(clip);
            if (layer < 0 || layer > 1_000_000) throw new ToolException("bad_args", "layer must be between 0 and 1000000");
            clip.layer.set(layer);
            destination.addClip(clip);
            BbsFilms.persist(ref);
        } catch (ToolException e) {
            throw e;
        } catch (Throwable t) {
            throw new ToolException("clip_create_failed", "BBS could not create this clip: " + t.getClass().getSimpleName() + ": " + String.valueOf(t.getMessage()));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", true);
        result.put("film", filmId);
        result.put("track", track);
        result.put("type", key);
        result.put("javaType", clip.getClass().getName());
        result.put("index", destination.get().size() - 1);
        result.put("tick", clip.tick.get());
        result.put("duration", clip.duration.get());
        result.put("layer", clip.layer.get());
        if (replay != null) result.put("replay", replay.uid.get());
        return result;
    }

    private static Object removeClip(JsonObject args) throws ToolException {
        String filmId = requiredString(args, "film");
        String track = requiredString(args, "track");
        int index = args.get("index").getAsInt();
        BbsFilms.Ref ref = BbsFilms.open(filmId);
        Clips clips;
        String replayId = null;
        if (track.equals("camera")) {
            clips = ref.film.camera;
        } else if (track.equals("pov") || track.equals("screen")) {
            replayId = requiredString(args, "replay");
            clips = BbsFilms.replay(ref.film, replayId).pov.actions;
        } else if (track.equals("action")) {
            replayId = requiredString(args, "replay");
            clips = BbsFilms.replay(ref.film, replayId).actions;
        } else {
            throw new ToolException("bad_args", "track must be camera, pov (legacy alias: screen), or action");
        }
        if (index < 0 || index >= clips.get().size()) throw new ToolException("not_found", "clip index is out of range");
        Clip removed = clips.get(index);
        clips.remove(removed);
        BbsFilms.persist(ref);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("removed", true);
        result.put("film", filmId);
        result.put("track", track);
        result.put("index", index);
        String removedType;
        if (track.equals("action")) removedType = String.valueOf(BBSMod.getFactoryActionClips().getTypeSilent(removed));
        else if (track.equals("pov") || track.equals("screen")) removedType = String.valueOf(BBSMod.getFactoryPovClips().getTypeSilent(removed));
        else removedType = String.valueOf(BBSMod.getFactoryCameraClips().getTypeSilent(removed));
        result.put("type", removedType);
        result.put("remaining", clips.get().size());
        if (replayId != null) result.put("replay", replayId);
        return result;
    }

    private static Target resolveTarget(JsonObject args) throws ToolException {
        String scope = requiredString(args, "scope");
        if (scope.equals("film")) {
            BbsFilms.Ref ref = BbsFilms.open(requiredString(args, "film"));
            return new Target(scope, ref.film, null, null, ref.film, ref);
        }
        if (scope.equals("replay")) {
            BbsFilms.Ref ref = BbsFilms.open(requiredString(args, "film"));
            Replay replay = BbsFilms.replay(ref.film, requiredString(args, "replay"));
            return new Target(scope, ref.film, replay, null, replay, ref);
        }
        if (scope.equals("settings")) {
            String moduleId = requiredString(args, "module");
            String categoryId = requiredString(args, "category");
            Settings settings = BBSMod.getSettings().modules.get(moduleId);
            if (settings == null) throw new ToolException("not_found", "No BBS settings module '" + moduleId + "'. Use bbs_list_settings_modules.");
            ValueGroup category = settings.categories.get(categoryId);
            if (category == null) throw new ToolException("not_found", "No category '" + categoryId + "' in settings module '" + moduleId + "'");
            return new Target(scope, null, null, settings, category, null);
        }
        throw new ToolException("bad_args", "scope must be film, replay, or settings");
    }

    private static BaseValue resolvePath(BaseValueGroup root, String path) throws ToolException {
        if (path == null || path.isBlank()) return root;
        String normalized = path.replace('/', '.');
        String[] parts = normalized.split("\\.");
        if (parts.length > 24) throw new ToolException("bad_args", "path is too deep (maximum 24 segments)");
        BaseValue current = root;
        for (String part : parts) {
            if (part.isBlank()) throw new ToolException("bad_args", "path contains an empty segment");
            if (!(current instanceof BaseValueGroup group)) throw new ToolException("not_a_group", "'" + part + "' cannot be traversed because its parent is not a group");
            current = group.get(part);
            if (current == null) throw new ToolException("not_found", "BBS value path not found at segment '" + part + "'");
        }
        return current;
    }

    private static BaseType fromJson(JsonElement value, int depth, int[] budget) throws ToolException {
        if (depth > MAX_JSON_DEPTH || budget[0]-- <= 0) throw new ToolException("payload_limit", "BBS value payload is too large or deeply nested");
        if (value == null || value.isJsonNull()) throw new ToolException("bad_args", "null is not a supported BBS value");
        if (value.isJsonObject()) {
            MapType map = new MapType(false);
            for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet()) {
                map.put(entry.getKey(), fromJson(entry.getValue(), depth + 1, budget));
            }
            return map;
        }
        if (value.isJsonArray()) {
            ListType list = new ListType();
            for (JsonElement item : value.getAsJsonArray()) list.add(fromJson(item, depth + 1, budget));
            return list;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return new ByteType(primitive.getAsBoolean());
        if (primitive.isString()) {
            String s = primitive.getAsString();
            if (s.length() > 16384) throw new ToolException("payload_limit", "String value exceeds 16384 characters");
            return new StringType(s);
        }
        if (primitive.isNumber()) {
            try {
                BigDecimal n = primitive.getAsBigDecimal();
                try {
                    long l = n.longValueExact();
                    if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) return new IntType((int) l);
                    return new LongType(l);
                } catch (ArithmeticException ignored) {
                    double d = n.doubleValue();
                    if (!Double.isFinite(d)) throw new NumberFormatException("non-finite number");
                    return new DoubleType(d);
                }
            } catch (NumberFormatException e) {
                throw new ToolException("bad_args", "Invalid numeric value");
            }
        }
        throw new ToolException("bad_args", "Unsupported JSON value");
    }

    private static Object toPlain(BaseType value, int depth, int[] budget) {
        if (value == null) return null;
        if (depth > 12 || budget[0]-- <= 0) return "<truncated>";
        if (value instanceof StringType string) return string.value;
        if (value instanceof NumericType numeric) return numeric.doubleValue();
        if (value instanceof MapType map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<String, BaseType> entry : map) {
                if (budget[0] <= 0) break;
                result.put(entry.getKey(), toPlain(entry.getValue(), depth + 1, budget));
            }
            return result;
        }
        if (value instanceof ListType list) {
            List<Object> result = new ArrayList<>();
            for (BaseType item : list) {
                if (budget[0] <= 0) break;
                result.add(toPlain(item, depth + 1, budget));
            }
            return result;
        }
        return value.toString();
    }

    private static String requiredString(JsonObject args, String key) throws ToolException {
        if (!args.has(key) || args.get(key).isJsonNull() || !args.get(key).isJsonPrimitive()) {
            throw new ToolException("bad_args", "Missing required string argument: " + key);
        }
        String value = args.get(key).getAsString();
        if (value.isBlank() || value.length() > 256) throw new ToolException("bad_args", key + " must be 1..256 characters");
        return value;
    }
}
