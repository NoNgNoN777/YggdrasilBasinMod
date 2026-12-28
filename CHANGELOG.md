# Changelog

## Yggdrasil Basin 1.3.0 — Fallen Branches (NeoForge 1.21.1 released; Fabric & 26.4 pending in-game playtest)

**In every world, new and old**

- Add seven Yggdrasil wood blocks: slab, fence, fence gate, door, trapdoor, button and pressure plate. Textures are vanilla dark oak's for now.
- Give the basin its own sound and air: a slow lush-cave music mood and drifting spore particles.
- Make the Ominous Trial in the Heartwood rooms harder than the normal one, with its own reward table. Only trunks generated after the update have it.
- Fallen world-tree branches appear in **new chunks** of ordinary Overworld biomes, pointing back towards the nearest world tree. They come in five looks (temperate, snowy, arid, lush, coastal), can all be walked into, and about one in three is someone's home (36% of 3,180 branches measured on eight seeds). A spot where the ground in front of the mouth is too steep to step in stays empty. Beach branches may lie level with the water; on Minecraft 26.4 snowy ones carry icicles.
- A Branch Keeper lives in the inhabited branches and trades wood, leaves, the local goods, a map to the world tree and one Root Key per player. The shop restocks with every new day, so sleeping through the night brings it on. Trades are read from datapack files; the log says when one of them leaves out the local goods.
- Minecraft 26.4: Yggdrasil wood is now in the tag that lets wood stop rain and count as ground, as dark oak is. 1.2.0 for 26.4 left it out, so rain may reach the rooms inside the trunk there.

**Only in worlds created with 1.3.0**

- Branches, some of them inhabited, also lie on the floor of the basins. With Generate Structures off they are bare, without houses or keepers.
- Rootbank towns are built in a new style: Yggdrasil wood, pale walls and coloured roofs, eight new kinds of home, new farm, map house, shrine and mason lots, a well on the plaza. Town sites, sizes and rewards are the same as before; older worlds keep the old town.

**For pack authors:** new tags `#yggdrasil:has_structure/fallen_branch`, `#yggdrasil:no_fallen_branch`, `#yggdrasil:branch_variant/*`, `#yggdrasil:branch_cannot_replace`, `#yggdrasil:fallen_branches`; `/yggdrasil info` now counts the biomes branches can grow in. See the [Modpack & server guide](docs/MODPACK-GUIDE.md).

## Yggdrasil Basin 1.2.0 — Modpack & Server Ready

- Lower minimum NeoForge 1.21.1 requirement from `21.1.268+` to `21.1.249+` so the mod loads in major modpacks (such as Craftoria and Tensura Neo Otherworld).
- Remove all `@Redirect` mixins across all 4 targets: `StructureMixin` (1.21.1) now injects at `Structure.generate` RETURN (resolving conflicts with StructBlend; `/place structure` inside basins is now filtered consistently with 26.4), and `DecorationMixin` (1.21.1 & 26.4) uses MixinExtras `@WrapOperation` while preserving the `1.1.1` Single Biome guard.
- Support modded strongholds (such as YUNG's Better Strongholds) via `#yggdrasil:sink_under_basin` (defaulting to `#minecraft:eye_of_ender_located`): strongholds sink beneath carved basins, tree roots avoid their chunk-local pieces in 1.2+ worlds, and infinite non-concentric modded strongholds defer to Heartwood/Canopy Walk when overlapping the tree's trunk core (via `allowStructure`/`blockedStart`) instead of suppressing Heartwood.
- Detect modded coastal, river, and swamp biomes via biome tags (`#minecraft:is_ocean`, `#minecraft:is_deep_ocean`, `#minecraft:is_beach`, `#minecraft:is_river`, `#c:is_swamp`, `#c:is_beach`, `#c:is_river`, `#c:is_ocean`, `#c:is_shallow_ocean`) in 1.2+ worlds without altering vanilla biome behavior.
- Add `#yggdrasil:allowed_in_basin` and `#yggdrasil:blocked_in_basin` structure tags; in 1.2+ worlds, modded structures are blocked inside basins by default unless opted in via `#yggdrasil:allowed_in_basin` or `#yggdrasil:sink_under_basin`.
- Add `/yggdrasil info` (OP level 2) to inspect `world_origin`, active features, biome water rule, structure tags, Stronghold placements, and cache sizes.
- Harden `BasinLayout` caching for multi-threaded pre-generation (avoiding full-cache clears and lock contention) and add `docs/MODPACK-GUIDE.md`, `docs/COMPAT-MATRIX.md`, and `tools/modpack-scan/`.

Validation: All 4 targets (NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4, NeoForge 26.4) passed GitHub Actions CI (6/6), minimum NeoForge `21.1.249` compile check, JAR audits, offline baselines, 100-basin `HeartwoodWalkCheck`, 32 JUnit tests (including `ModpackRulesTest` and `MixinApplyTest` across all 5 mixin directories), and `DataPackCheck26_4`. Author live playtesting passed in **Craftoria 1.37.0** (NeoForge `21.1.249`, 523 mods with C2ME, Tectonic, and YUNG's Better Strongholds); Tensura Neo Otherworld, Fantasy MC Fabric, and full multiplayer coverage remain unverified.

## Yggdrasil Basin 1.1.1 — Hotfix

- **New 64×64 Root Key artwork:** Replaced the minimal 16×16 `root_key` item texture with a detailed 64×64 pixel-art key featuring a leafy world-tree canopy framing a glowing amber core, braided root shaft with gold collars, and gold-trimmed teeth set with cyan gems.
- **Fix Single Biome / feature-stripped world crash:** Guard `DecorationMixin` against biomes whose placed features are missing from the chunk generator's `featuresPerStep` index, preventing `IndexOutOfBoundsException: -1` in Single Biome worlds or modpacks that strip vanilla biome features.
- **Fix hidden door tunnel floor gap:** Reroute the outside button redstone line beneath the floor and behind the right wall so the 1×2 flush door entrance corridor stays completely solid (`yggdrasil_planks` floor and `yggdrasil_wood` walls) with no exposed redstone slot.
- **Add Creative Mode tabs for all mod items:** `Yggdrasil Wood`, `Stripped Yggdrasil Wood`, `Yggdrasil Planks`, and `Yggdrasil Stairs` now appear in Building Blocks; `Yggdrasil Leaves` appears in Natural Blocks; `Root Key` appears in Ingredients across all 4 targets.
- **Fix NeoForge `world_origin` event priority:** Subscribe `CreateSpawnPosition` with `EventPriority.HIGHEST` and `receiveCanceled = true` so spawn-modifying mods cannot prevent a new world from stamping its `1.1` origin rules.
- **Guard `/yggdrasil locate` in non-noise worlds:** Return a clear failure message in Superflat or Debug worlds instead of fake coordinates.
- **Restrict basin salmon spawns to sunlit water:** Require open sky or sky light ≥ 12 (`Y >= 2`) so salmon spawn in basin ponds and lakes rather than dark underground caves.
- **Polish & metadata:** Clarify `Key to the Deep` advancement text (en/th) to mention Old Landings, add authors/URLs and minimum `fabric-api` bounds to mod metadata, tighten 1.1.0 validation notes, stop GitHub Actions from cancelling `main` builds mid-run, and organize `release/` into per-version subfolders (`1.1.1/`, `1.1.0/`, `1.0.1/`, `legacy/`).

Validation: All 4 targets (NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4, NeoForge 26.4) passed JAR audits, offline baselines, 100-basin `HeartwoodWalkCheck`, 26 JUnit tests (including Single Biome Desert and solid door tunnel simulations), `DataPackCheck26_4`, and live Dedicated Server checks (normal Overworld + real arrow button test + Single Biome Desert + Superflat `/yggdrasil locate`). Full client multiplayer testing remains unverified.

## Yggdrasil Basin 1.1.0 — Heartwood & Yggdrasil Wood

- Add the Heartwood labyrinth inside each world tree (when clear of strongholds): ten floors descending from the Canopy Walk lookout or a core bubble lift down to the Vault Hall beneath the roots, with ring corridors, 8 Trial Spawner fight rooms, 3 secret rooms behind mangrove-root curtains with moss clues, a root bubble lift back up, verdant froglight stair markers, and a Root Hall lectern with the warden's journal.
- Add a flush 1×2 hidden sticky-piston bark door at the base of every tree trunk: inside stone button on all trees, and a camouflaged outside dark-oak button with subtle moss clues on trees without a Canopy Walk.
- Add the Root Key (from Heartwood key chests, Trial Spawner rewards, and Old Landings) and a central Vault Hall vault that each player can open once.
- Add Yggdrasil Wood, Stripped Yggdrasil Wood, Planks, and Stairs: harder than dark oak, slow to burn and barely spreading fire, 2× furnace burn time, and excluded from `#minecraft:logs` so tree-felling mods leave the giant trunk alone. Yggdrasil Leaves also barely spread fire across all worlds.
- Salmon now appear in basin water.
- Only new worlds created with 1.1.0 (with Generate Structures enabled) get the Heartwood labyrinth and Yggdrasil Wood trunks; existing 1.0.1 or older worlds keep their original generation rules and dark-oak trunks automatically.

Validation: All 4 targets (NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4, NeoForge 26.4) passed GitHub Actions CI (6/6), offline baselines, 100-basin `HeartwoodWalkCheck`, 25 JUnit tests (including Mojang-rules redstone simulation), `DataPackCheck26_4`, and live Dedicated Server verification (worldgen, secret door redstone toggle, all 14 loot tables, reload persistence, and 1.0.1 → 1.1.0 save upgrade compatibility). In-game singleplayer testing was performed by the author on NeoForge 1.21.1 and 26.4; full multiplayer coverage remains unverified.

**Before updating:** back up your save. If the mod is removed from a 1.1.0 world, the whole trunk disappears, because it is now built from the mod's own blocks.

## Yggdrasil Basin 1.0.1 — Minecraft 26.4 Support (Fabric 26.4 & NeoForge 26.4)

- Add Minecraft Java 26.4 support for both **Fabric** and **NeoForge**, sharing the same pure world-generation planner (`src/main/java`) and a loader-neutral 26.4 integration layer (`ports/common-26.4`).
- Port terrain carving, 16×16×16 per-block basin biome painting, heightmap priming (`WORLD_SURFACE_WG` / `OCEAN_FLOOR_WG`), structure filtering, stronghold lowering, Rootbank towns, Canopy Walks, river journals, expedition maps, and `yggdrasil_leaves` foliage tinting to Minecraft 26.4 APIs.
- Convert block and Rootbank chest loot tables to the Minecraft 26.4 `condition`/`modifier` schema, update `/yggdrasil locate` to use `PermissionProviderCheck`, and match `grass_block` alongside `#minecraft:dirt` for groves, flush ground lights, and boulders.
- Store world origin under `yggdrasil:world_origin` with read-only carryover from 1.21.1 `data/yggdrasil_world_origin.dat` saves.

Validation: Both Fabric 26.4 and NeoForge 26.4 passed GitHub Actions CI, 14 JUnit loader tests (`MixinApplyTest`, `CommandTreeTest`, `TerrainAndSoilTest`, `WorldOriginTest`, `ExpeditionTradeTest`, `BaseHeightTest`, `StructureLookupTest`), `DataPackCheck26_4`, Dedicated Server 2-boot + `.mca` chunk verification, and author in-game playtesting. Full multiplayer coverage and upgrading existing 1.21.1 worlds to 26.4 remain unverified.

Requires Minecraft Java 26.4 and Java 25, with either Fabric Loader 0.20.1+ and Fabric API for 26.4, or NeoForge 26.4.0.16-beta+.

## Yggdrasil Basin 1.0.1 — Multi-Loader Release (NeoForge 1.21.1 & Fabric 1.21.1)

- Add Fabric support for Minecraft Java 1.21.1 alongside NeoForge 1.21.1, sharing the same world-generation planner, terrain, Rootbank towns, Canopy Walks, river journals, expedition maps, and stronghold lowering rules.
- Separate loader-neutral core code (`src/main/java`) from NeoForge (`src/neoforge/java`) and Fabric (`ports/fabric-1.21.1`) adapters, keeping client-only foliage tint registration isolated from server entrypoints.
- Preserve existing-world generation rules by stamping `yggdrasil_world_origin` only on new-world initial spawn, never on existing world load.
- Clear `BasinLayout` and `CanopyWalk` caches on Overworld unload and invalidate layout cache when `Generate Structures` toggles.
- Migrate builds to Gradle Wrapper / ModDevGradle (NeoForge) and Fabric Loom (Fabric) with automated offline baseline, save/cache, and JAR verification checks.

Validation: Both NeoForge 1.21.1 and Fabric 1.21.1 passed offline build, baseline, save/cache, and JAR checks. Fabric 1.21.1 was playtested in-game by the author; full runtime coverage and dedicated-server gameplay remain unverified.

Requires Minecraft Java 1.21.1 and Java 21, with either NeoForge 21.1.268+ (21.1.x) or Fabric Loader 0.20.1+ and Fabric API for 1.21.1. Install only one JAR matching your loader on both client and server.

## Yggdrasil Basin 0.9.6 — Rootbank Expeditions

- Trade with journeyman cartographers for a chance to find a map leading to a world tree.
- Explore three sizes of Rootbank settlements, from market towns to craft towns and river ports with signal towers.
- Follow river journals, flags and lanterns to old landings beneath the roots. Some basins without towns hide abandoned warehouses.
- Navigate wider turning bays and raised crossings over ponds and lakes.
- Climb a lantern-lit Canopy Walk where the terrain allows. The new route follows the roots and trunk to a 6×6 lookout with hanging roots along the way.

Back up your save before updating. Start a new world with Generate Structures enabled for the full experience. Existing worlds retain their original generation rules, including the previous walk design in 0.9.5 worlds.

Requires Minecraft Java 1.21.1, Java 21 and NeoForge 21.1.268 or later in the 21.1.x series. Install the same version on both client and server.

## 0.8.2 — Beta candidate

- Restore lighting in the upper floor of the Rootbank trade hall.
- Restrict `/yggdrasil locate` to permission level 2.
- Show verified and provisional village locations distinctly in the local seed finder.
- Include the 0.8.1 staircase fix, landmark buildings, guild banners and lore rewards.

Validation: NeoForge build and offline checks passed; gameplay testing remains pending. Use a new world.

## 0.8.0–0.8.1

- Expand Rootbank into river towns with 16–20 homes and civic buildings.
- Add one merchant manor or archive per town and four mod reward containers.
- Target towns in 3–4 of every 8 basins; measured 44% in the developer's offline sample, not a guarantee for a given seed.

## 0.7.0–0.7.3

- Lower strongholds beneath excavated terrain.
- Widen suitable coastal waterfalls and create river-port villages.
- Check all 36 cells of the boat-turning area for bridge obstructions.

Earlier design history is retained in [docs/archive](docs/archive/README.md).
