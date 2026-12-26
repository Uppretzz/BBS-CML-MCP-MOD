# Universal BBS Control — first implementation milestone

This patch extends the existing `BBS-CML-MCP-MOD` project. It does not replace the Fabric addon, HTTP MCP server, configuration, permissions, or existing tools.

## Added MCP tools

- `bbs_get_api_capabilities` — reports the live BBS version, registered camera/screen/action clip types, form types, models, settings modules, interpolation names, and supported scopes.
- `bbs_get_editor_context` — reports whether the BBS dashboard and film editor are open and which film is active.
- `bbs_list_settings_modules` — lists settings modules and categories.
- `bbs_list_clip_types` — enumerates clip factories at runtime, including types registered by compatible BBS addons.
- `bbs_inspect_value_tree` — inspects film, replay, or settings values. Traversal has depth and node limits.
- `bbs_set_value` — updates a typed BBS leaf value and persists through BBS. It checks that the JSON value matches the existing BBS value type and attempts an in-memory rollback if update or persistence fails.
- `bbs_create_clip` — creates any type registered in BBS's camera, screen-effects, or action clip factory.
- `bbs_remove_clip` — removes a clip from a camera/screen-effects or replay-action track; MCP confirmation is required.

## Examples

Discover what the installed BBS build exposes:

```json
{"name":"bbs_get_api_capabilities","arguments":{}}
```

List available camera, screen-effects, or action clip types:

```json
{"name":"bbs_list_clip_types","arguments":{"track":"all"}}
```

Inspect the active film's value tree:

```json
{"name":"bbs_inspect_value_tree","arguments":{"scope":"film","film":"Christmas","maxDepth":6,"maxNodes":600}}
```

Inspect a replay's values:

```json
{"name":"bbs_inspect_value_tree","arguments":{"scope":"replay","film":"Christmas","replay":"REPLAY-UID"}}
```

Change a clip property after inspecting the tree (example path only; use the actual path returned by the inspector):

```json
{"name":"bbs_set_value","arguments":{"scope":"film","film":"Christmas","path":"camera.0.duration","value":120}}
```

Create a clip using a type returned by `bbs_list_clip_types`:

```json
{"name":"bbs_create_clip","arguments":{"film":"Christmas","track":"camera","type":"bbs:dolly","tick":0,"duration":100,"properties":{}}}
```

For a replay action clip, set `track` to `action` and provide the replay UID. For a POV clip, set `track` to `pov`, provide the replay UID, and use a type returned by `bbs_list_clip_types`. The older `screen` value is accepted as an alias for `pov`.

Inspect and edit a settings category:

```json
{"name":"bbs_list_settings_modules","arguments":{}}
{"name":"bbs_inspect_value_tree","arguments":{"scope":"settings","module":"bbs","category":"general"}}
```

The `module` and `category` names must come from the discovery results. `bbs_set_value` uses the same scope/module/category fields plus a `path` and a JSON `value`.

## Safety and compatibility design

- Uses BBS's native `ValueGroup`, `ValueList`, `BaseValueBasic`, `MapFactory`, `Clips`, and persistence APIs.
- Does not use reflection to write arbitrary fields and does not expose arbitrary Java method execution.
- A missing or mismatched optional BBS module is isolated during registration; Minecraft and the other bridge tools remain available.
- Generic value writes are limited to typed leaf values. Structural groups/lists are not replaced wholesale.
- Value-tree inspection is bounded to avoid unbounded responses.
- Clip durations are limited to BBS's own `Clip.MAX_DURATION_TICKS`.
- Destructive clip removal uses the existing MCP `confirm=true` protection.

## Current scope (be honest)

This is a substantial generic-control layer, not proof of unrestricted access to every BBS subsystem. It adds discovery and native value/clip control. Dedicated APIs are still needed for playback transport, render-queue lifecycle, import/export workflows, UI selection/undo history, resource-pack editing, and any subsystem that is not represented by the exposed value tree or clip factories. Those should be added as typed adapters after inspecting their actual BBS APIs.

The patch must pass the repository's TypeScript registry tests and GitHub Actions compile before use. A successful compile does not replace an in-game test with the user's exact Minecraft, Fabric, BBS, and addon set.
