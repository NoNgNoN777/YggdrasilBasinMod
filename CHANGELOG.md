# Changelog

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
