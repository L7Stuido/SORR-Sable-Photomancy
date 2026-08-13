# Sable Photomancy

Language: English | [简体中文](README.zh-CN.md)

**Capture form. Preserve memory. Project reality.**

Sable Photomancy is a standalone blueprint mod built around capturing structures with a camera, preserving them on film, and projecting their blueprints back into the world. It also provides blueprint editing, material handling, placement tools, and compatibility hooks for Sable sub-levels and supported contraptions.

The public API is still evolving and does not promise long-term binary stability yet.

## Features

- Save and load Sable sub-level blueprints.
- Save blocks, block entities, regular entities, and Create contraption entities.
- Provide block mapper, entity mapper, and global blueprint event extension points.
- Provide OP-only commands for saving and loading blueprints.
- Provide an LDLib2-powered `sable_schematic_api:blueprint_tool` in-game tool.
- Create compatibility:
  - Remaps contraption entity `Contraption.Anchor` data.
  - Saves and restores Super Glue through sidecar data.
- Simulated Project compatibility:
  - Saves and restores swivel-bearing / plate connections.
  - Saves and restores rope-winch / rope-connector rope strands.
  - Reuses Physics Staff persisted locks for the blueprint tool's static sub-level mode.
  - Skips temporary launched plunger entities to avoid saving invalid runtime state.
- Synaxis weld-door compatibility:
  - Adds a Door Mode to limited hinge and slider welds.
  - Right-click the welded B body, or power the configured control position with redstone, to travel between the two limits.
  - Keeps B locked to the selected endpoint, with physics-step velocity matching while A is moved by a tool gun.
  - Supports Linear, preset Bezier, and editable Custom Bezier motion curves.

## Versions And Dependencies

Required runtime dependencies:

- Minecraft `1.21.1`
- NeoForge `21.1.226+`
- Sable `1.1.3+`
- LDLib2 `2.2.6+`

Optional compatibility dependencies:

- Create `6.0.10+`
- Simulated Project `1.1.3+`
- Create: Copycats+ `3.0.4+`
- Drive By Wire `0.2.7+`
- Synaxis `1.5.0+` (required only for weld-door mode; the Synaxis jar is not bundled)

Compatibility mappers and events are only registered when the corresponding optional mod is loaded.

## Synaxis Door Mode

Install Synaxis and create a hinge or slider weld with limits enabled. In the Synaxis weld panel, enable Door Mode and choose a motion curve. Custom Bezier exposes editable P1/P2 control points in the same panel. The selected curve is stored with the weld.

When the weld is active, right-clicking the welded B body toggles between its lower and upper limit. A redstone signal at the B selection/control position performs the same toggle automatically. The endpoint is server-authoritative and B's physics velocity is matched to A during each physics step, so gravity, acceleration, and large tool-gun movements do not leave it drifting away from the limit.

## Usage

OP commands:

```text
/sablebp save <pos> <radius> <name>
/sablebp load <name>
```

Command-created blueprints are stored in the world directory under `sable_blueprints/<name>.nbt`.

In-game tool:

```text
/give @p sable_schematic_api:blueprint_tool
```

- Hold the tool and left click to select the start and end points.
- Shift + left click clears the current selection and selected load blueprint.
- Press Tab while holding the tool to open the blueprint UI.
- Save exports the selected area to the client-side `Sable-Schematics/<name>.nbt` folder.
- Select a local blueprint in the UI, then right click to upload it to the server and place it at the look target.

Tool-based saving and loading also require OP permission, and the player must be holding the blueprint tool.

## Build Prerequisites

- JDK 21.
- Git.
- The Gradle wrapper is included, so clean clones can use `./gradlew` or `./gradlew.bat`.
- Download the following optional compatibility test jars into this project's `libs/` directory:

```text
libs/create-aeronautics-1.1.3.jar
libs/copycats.jar
libs/drivebywire-0.2.7.jar
```

These jars are only used for local compilation and development runs of optional compatibility code. They are not part of this project's source code and should not be bundled into this project's release jar.

If a compatibility jar is needed only for compilation and currently breaks local `runClient`, place it under `compileOnlyLibs/` instead:

```text
compileOnlyLibs/<mod-name>.jar
```

Jars in `compileOnlyLibs/` are added to `compileOnly` only. They are not added to `localRuntime` and will not be loaded by local NeoForge runs.

Build:

```powershell
./gradlew.bat build
```

The current release artifacts are also kept under `dist/` for convenience.

Generate Javadocs:

```powershell
./gradlew.bat javadoc
```

## Developer API

Public API package:

```text
dev.rew1nd.sableschematicapi.api.blueprint
```

Main extension points:

- `SableBlueprintBlockMapper`: modify or clear block entity NBT, then restore runtime state after loading.
- `SableBlueprintEntityMapper`: modify, skip, or restore entity NBT.
- `SableBlueprintEvent`: store global sidecar data for cross-block, cross-entity, or manager-owned state.
- `BlueprintSaveSession` / `BlueprintPlaceSession`: expose blueprint-local references, sub-level UUID mappings, block position mappings, and UUID allocation.

Developer documentation is currently maintained in source Javadocs to keep it close to the draft API.

## Known Limitations

- Current blueprints mainly save Sable sub-level contents. Regular root-world blocks are not part of the same reference mapping.
- Rotation and mirroring are not exposed as stable features yet. Existing compatibility behavior mainly assumes translation.
- Blueprint NBT format is currently v1 and does not support legacy plot payloads.
- Optional compatibility depends on the runtime NBT / API structure of the targeted mod versions and may change with upstream updates.

## License

Unless otherwise stated, this repository's source code is licensed under the [MIT License](LICENSE.md).

You may use, copy, modify, distribute, sublicense, or include this mod in modpacks under the terms of the MIT License. Please do not impersonate Sable, Sable Photomancy, or an official compatibility build.

Third-party dependencies and jars placed under `libs/` are not covered by this project's source license. Follow their own licenses and distribution terms.
