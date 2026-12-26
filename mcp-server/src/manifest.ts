import { z, type ZodRawShape } from "zod";

/**
 * Single source of truth for tools. Every entry here MUST have a matching
 * handler in the Fabric addon (addon/.../tools/ToolRegistry.java); the shared
 * file ../docs/tools.json is generated from this list and checked by CI.
 *
 * access:
 *   read        - inspects state only
 *   modify      - changes game / BBS state, reversible
 *   destructive - large or irreversible; requires `confirm: true`
 * authority:
 *   client      - runs on the Minecraft client thread
 *   server      - needs integrated-server (singleplayer) or op rights
 *   bbs         - BBS CML data, client side
 *   scene       - combines Minecraft and BBS data
 */
export type Access = "read" | "modify" | "destructive";
export type Authority = "client" | "server" | "bbs" | "scene";

export interface ToolDef {
  name: string;
  description: string;
  access: Access;
  authority: Authority;
  shape: ZodRawShape;
}

const pos = { x: z.number().int(), y: z.number().int(), z: z.number().int() };
const dim = z.string().optional().describe("Dimension id, e.g. minecraft:overworld. Defaults to the player's.");
const film = z.string().min(1).describe("BBS film (project) id");
const replay = z.string().min(1).describe("Replay UID inside the film (stable identifier returned by bbs_list_replays)");
const confirm = z.boolean().optional().describe("Must be true for destructive operations");

const t = (name: string, access: Access, authority: Authority, description: string, shape: ZodRawShape = {}): ToolDef =>
  ({ name, access, authority, description, shape });

export const TOOLS: ToolDef[] = [
  // ---- Minecraft runtime
  t("minecraft_status", "read", "client", "Connection status of the bridge: Minecraft version, loader, world loaded, BBS present."),
  t("minecraft_get_runtime_info", "read", "client", "Minecraft/Fabric/Java versions and loaded mod ids."),
  t("minecraft_get_current_screen", "read", "client", "Class name of the screen currently open, or null."),
  t("minecraft_get_connection_status", "read", "client", "Singleplayer vs multiplayer, integrated server availability and permission level."),

  // ---- World
  t("minecraft_get_world_info", "read", "client", "Dimension, time, weather, difficulty, spawn and game mode of the current world."),
  t("minecraft_get_block", "read", "client", "Block id and state at a position (chunk must be loaded).", { ...pos, dimension: dim }),
  t("minecraft_scan_blocks", "read", "client", "Bounded scan of a box; returns palette and non-air blocks. Max 32768 blocks per call.",
    { from: z.object(pos), to: z.object(pos), includeAir: z.boolean().optional() }),
  t("minecraft_get_loaded_chunks", "read", "client", "Loaded chunk coordinates around the player within a radius.", { radius: z.number().int().min(1).max(16).optional() }),

  // ---- Blocks
  t("minecraft_set_block", "modify", "server", "Set one block (id plus optional state properties).",
    { ...pos, block: z.string(), properties: z.record(z.string(), z.string()).optional() }),
  t("minecraft_fill_region", "modify", "server", "Fill a box with a block. Volumes over 4096 blocks need confirm=true; hard cap 100000. Loaded chunks only.",
    { from: z.object(pos), to: z.object(pos), block: z.string(), confirm }),

  // ---- Entities
  t("minecraft_list_entities", "read", "client", "List loaded entities near the player.",
    { radius: z.number().min(1).max(128).optional(), type: z.string().optional() }),
  t("minecraft_get_entity_info", "read", "client", "Details of one entity by uuid.", { uuid: z.string().uuid() }),
  t("minecraft_spawn_entity", "modify", "server", "Spawn an entity type at a position.",
    { type: z.string(), x: z.number(), y: z.number(), z: z.number(), customName: z.string().max(64).optional() }),
  t("minecraft_remove_entity", "destructive", "server", "Remove an entity by uuid (not players).", { uuid: z.string().uuid(), confirm }),

  // ---- Player
  t("minecraft_get_player_info", "read", "client", "Name, uuid, position, rotation, health, food, xp, game mode."),
  t("minecraft_get_player_inventory", "read", "client", "Inventory, hotbar selection, armor and offhand."),
  t("minecraft_set_player_position", "modify", "server", "Teleport the local player.",
    { x: z.number(), y: z.number(), z: z.number(), yaw: z.number().optional(), pitch: z.number().optional() }),

  // ---- Commands / chat / environment
  t("minecraft_send_chat", "modify", "client", "Send a chat message as the local player.", { message: z.string().min(1).max(256) }),
  t("minecraft_execute_command", "modify", "client", "Run a Minecraft command (no leading slash) through the normal command system and permissions.",
    { command: z.string().min(1).max(512) }),
  t("minecraft_get_chat_history", "read", "client", "Recent chat lines.", { limit: z.number().int().min(1).max(100).optional() }),
  t("minecraft_set_time", "modify", "server", "Set world time of day in ticks (0 = sunrise, 6000 = noon, 13000 = night).", { time: z.number().int().min(0).max(24000) }),
  t("minecraft_set_weather", "modify", "server", "Set weather.", { weather: z.enum(["clear", "rain", "thunder"]) }),

  t("minecraft_break_block", "modify", "server", "Break a block (drops items).", { ...pos }),
  t("minecraft_replace_blocks", "modify", "server", "Replace only blocks matching `replace` inside a box. Same size limits as fill_region.",
    { from: z.object(pos), to: z.object(pos), replace: z.string(), block: z.string(), confirm }),
  t("minecraft_give_item", "modify", "server", "Give items to the local player.", { item: z.string(), count: z.number().int().min(1).max(64).optional() }),

  // ---- BBS CML
  t("bbs_status", "read", "bbs", "BBS CML availability, version, and whether the dashboard/film panel is open."),
  t("bbs_list_models", "read", "bbs", "Model keys known to the BBS model manager (models/<id>)."),
  t("bbs_get_model_info", "read", "bbs", "Bones count, head bone, animation names and anchor of a BBS model.", { model: z.string() }),
  t("bbs_get_model_bones", "read", "bbs", "Bone hierarchy (key, parent, children) of a BBS model.", { model: z.string() }),
  t("bbs_list_projects", "read", "bbs", "BBS projects are called films. Lists film ids."),
  t("bbs_get_project", "read", "bbs", "Summary of a film: replays (actors), camera clips, length.", { film }),
  t("bbs_save_project", "modify", "bbs", "Persist a film through the BBS film manager.", { film }),
  t("bbs_list_replays", "read", "bbs", "Replays (BBS actors) of a film with form type, label and uuid.", { film }),
  t("bbs_get_keyframes", "read", "bbs", "Keyframes of one channel of a replay (e.g. x, y, z, yaw).", { film, replay, channel: z.string() }),
  t("bbs_add_keyframe", "modify", "bbs", "Insert a keyframe into a replay channel.",
    { film, replay, channel: z.string(), tick: z.number().min(0), value: z.number() }),
  t("bbs_delete_keyframe", "destructive", "bbs", "Delete a keyframe by index.", { film, replay, channel: z.string(), index: z.number().int().min(0), confirm }),
  t("bbs_get_bone_transform", "read", "bbs", "Pose transform of a bone in a replay's model form.", { film, replay, bone: z.string() }),
  t("bbs_set_bone_transform", "modify", "bbs", "Set translate/rotate/scale of a bone in a replay's model form pose.",
    { film, replay, bone: z.string(),
      translate: z.tuple([z.number(), z.number(), z.number()]).optional(),
      rotate: z.tuple([z.number(), z.number(), z.number()]).optional(),
      scale: z.tuple([z.number(), z.number(), z.number()]).optional() }),
  t("bbs_get_camera", "read", "bbs", "Camera clips of a film.", { film }),

  t("bbs_create_project", "modify", "bbs", "Create an empty film (BBS project) and save it.", { film }),
  t("bbs_set_interpolation", "modify", "bbs", "Set the interpolation of one keyframe (e.g. linear, constant, sine_inout, quad_out).",
    { film, replay, channel: z.string(), index: z.number().int().min(0), interpolation: z.string() }),
  t("bbs_list_animations", "read", "bbs", "Animation names that ship with a BBS model.", { model: z.string() }),
  t("bbs_create_camera_clip", "modify", "bbs", "Add a fixed (idle) camera clip to a film timeline.",
    { film, tick: z.number().int().min(0), duration: z.number().int().min(1), x: z.number(), y: z.number(), z: z.number(),
      yaw: z.number().optional(), pitch: z.number().optional(), layer: z.number().int().min(0).optional() }),
  t("bbs_delete_clip", "destructive", "bbs", "Delete a camera clip by index (see bbs_get_camera).", { film, index: z.number().int().min(0), confirm }),
  t("bbs_set_clip_duration", "modify", "bbs", "Change a camera clip's duration in ticks.", { film, index: z.number().int().min(0), duration: z.number().int().min(1) }),

  // ---- Scene (Minecraft + BBS)
  t("scene_get_overview", "read", "scene", "Combined snapshot: player, nearby entities, open film, replays and their entity links."),
  t("scene_list_actors", "read", "scene", "BBS replays with their world position (if live) and linked Minecraft entity uuid.", { film: film.optional() }),
  t("scene_get_actor_entity_relationship", "read", "scene", "Report the replay UID and best-effort live ActorEntity relationship; BBS 3.0 currently does not expose the public replay-to-entity mapping.", { film, replay }),
  t("scene_create_actor", "modify", "scene", "Create a BBS actor (replay) using a BBS model at a world position and save the film.",
    { film, model: z.string(), x: z.number(), y: z.number(), z: z.number(), yaw: z.number().optional(), label: z.string().max(64).optional() }),
  t("scene_remove_actor", "destructive", "scene", "Remove a BBS actor (replay) from a film.", { film, replay, confirm }),
  t("scene_set_actor_position", "modify", "scene", "Set an actor's position at a tick (inserts x/y/z keyframes) and save.",
    { film, replay, tick: z.number().min(0).optional(), x: z.number(), y: z.number(), z: z.number(), yaw: z.number().optional() }),
  t("scene_set_camera_target", "modify", "scene", "Add a camera clip placed at a distance from a target point, looking at it.",
    { film, tick: z.number().int().min(0), duration: z.number().int().min(1), targetX: z.number(), targetY: z.number(), targetZ: z.number(),
      distance: z.number().min(0.5).max(64), azimuth: z.number().optional().describe("Degrees around the target; 0 = camera south (+Z) of target"),
      elevation: z.number().optional().describe("Degrees above the target; default 10") }),

  // ---- Universal BBS control (typed native value tree + dynamic clip factories)
  t("bbs_get_api_capabilities", "read", "bbs", "Discover registered BBS clip types, form types, models, settings modules, and supported control surfaces."),
  t("bbs_get_editor_context", "read", "bbs", "Inspect the current BBS dashboard and active film editor context."),
  t("bbs_list_settings_modules", "read", "bbs", "List BBS settings modules and their categories."),
  t("bbs_list_clip_types", "read", "bbs", "List clip types registered at runtime by BBS and compatible addons.",
    { track: z.enum(["all", "camera", "pov", "screen", "action"]).optional() }),
  t("bbs_inspect_value_tree", "read", "bbs", "Inspect the native BBS value tree for a film, replay, or settings category. Paths use dot notation; output is bounded.",
    { scope: z.enum(["film", "replay", "settings"]), film: film.optional(), replay: replay.optional(), module: z.string().optional(), category: z.string().optional(),
      path: z.string().optional(), maxDepth: z.number().int().min(1).max(10).optional(), maxNodes: z.number().int().min(10).max(2000).optional() }),
  t("bbs_set_value", "modify", "bbs", "Change a typed leaf value in a BBS film, replay, or settings category, then save through BBS. Structural groups and lists require dedicated actions.",
    { scope: z.enum(["film", "replay", "settings"]), film: film.optional(), replay: replay.optional(), module: z.string().optional(), category: z.string().optional(),
      path: z.string(), value: z.union([z.string(), z.number(), z.boolean(), z.record(z.string(), z.any()), z.array(z.any())]) }),
  t("bbs_create_clip", "modify", "bbs", "Create a clip from the BBS camera, replay POV, or replay-action factory. POV and action tracks require a replay UID.",
    { film, track: z.enum(["camera", "pov", "screen", "action"]), replay: replay.optional(), type: z.string(), tick: z.number().int().min(0),
      duration: z.number().int().min(1).max(1000000), layer: z.number().int().min(0).max(1000000).optional(),
      properties: z.record(z.string(), z.any()).optional() }),
  t("bbs_remove_clip", "destructive", "bbs", "Remove a camera, replay POV, or replay-action clip by index. POV and action tracks require a replay UID; requires confirm=true.",
    { film, track: z.enum(["camera", "pov", "screen", "action"]), replay: replay.optional(), index: z.number().int().min(0), confirm }),
];

/**
 * Tools that have a real handler in the Fabric addon. The MCP server registers ONLY these.
 * The rest of TOOLS is the roadmap. test/registry.test.ts checks this set against the Java sources.
 */
export const IMPLEMENTED = new Set<string>([
  "minecraft_status", "minecraft_get_runtime_info", "minecraft_get_current_screen", "minecraft_get_connection_status",
  "minecraft_get_world_info", "minecraft_get_chat_history", "minecraft_get_loaded_chunks", "bbs_get_model_info", "minecraft_get_block", "minecraft_scan_blocks", "minecraft_get_player_info", "minecraft_get_player_inventory",
  "minecraft_list_entities", "minecraft_get_entity_info", "minecraft_send_chat", "minecraft_execute_command",
  "minecraft_set_time", "minecraft_set_weather",
  "minecraft_set_block", "minecraft_break_block", "minecraft_fill_region", "minecraft_replace_blocks",
  "minecraft_spawn_entity", "minecraft_remove_entity", "minecraft_set_player_position", "minecraft_give_item",
  "bbs_status", "bbs_list_models", "bbs_get_model_bones", "bbs_list_animations", "bbs_list_projects", "bbs_get_project",
  "bbs_create_project", "bbs_save_project", "bbs_list_replays", "bbs_get_keyframes", "bbs_add_keyframe", "bbs_delete_keyframe",
  "bbs_set_interpolation", "bbs_get_bone_transform", "bbs_set_bone_transform", "bbs_get_camera",
  "bbs_create_camera_clip", "bbs_delete_clip", "bbs_set_clip_duration",
  "scene_get_overview", "scene_list_actors", "scene_get_actor_entity_relationship",
  "scene_create_actor", "scene_remove_actor", "scene_set_actor_position", "scene_set_camera_target",
  "bbs_get_api_capabilities", "bbs_get_editor_context", "bbs_list_settings_modules", "bbs_list_clip_types",
  "bbs_inspect_value_tree", "bbs_set_value", "bbs_create_clip", "bbs_remove_clip",
]);

export const byName = new Map(TOOLS.map((d) => [d.name, d]));
