# Yggdrasil Basin Multi-Version & Multi-Loader Port Status Matrix

Updated 10 December 2026 · Branch `feat/1.0.1-multiloader-and-ports` (stacked on `feat/1.0.1-baseline-and-build` from `main` `e254fc6`).

> **Important status boundary:** Building and passing offline audits does **not** certify in-game or dedicated-server runtime behavior. No Minecraft client, GameTest, or dedicated server was launched. Only `NeoForge 1.21.1` has prior release history (`0.9.6`); Fabric `1.21.1` and Fabric `26.4` are **build-verified / offline-audited candidates pending owner in-game and server testing**.

## 1. Target Support Matrix

| Target | Project / Path | Toolchain (Verified 10 Dec 2026) | Build Passed | Offline Verified | In-Game Verified | Server Verified | Released | Built JAR SHA-256 (Local) |
|---|---|---|---|---|---|---|---|---|
| **NeoForge 1.21.1** | Root (`build.gradle`) | Gradle `9.2.1`, ModDevGradle `2.0.150`, NeoForge `21.1.268`, JDK `21.0.13.1` | Yes | Yes (Layer 1, Layer 2, Canopy, Village, Boat, Perf/Save, JAR audit) | Prior 0.9.6 stair check only | Pending | 0.9.6 (base) | `2a7a82cb8f748a0143ecad19d9b09dc27ac030cbc8fef45fca4776132b9310b7` (`yggdrasil-basin-0.9.6.jar`, 200 entries) |
| **Fabric 1.21.1** | `ports/fabric-1.21.1/` | Gradle `9.8.2`, `fabric-loom-remap` `1.19.7`, Loader `0.20.1`, Fabric API `0.116.19+1.21.1`, Mojang mappings, JDK 25 (`--release 21`) | Yes | Yes (Shared Layer 1/2 core, `verifyModJar`, server-safety check, Intermediary mixin remap verified) | Pending | Pending | No | `451bdda51be12e50fa4ce9382092c1e9b5a7e39247a69fc15da484f0226204ed` (`yggdrasil-basin-0.9.6-fabric-1.21.1.jar`, 201 entries) |
| **Fabric 26.4** | `ports/fabric-26.4/` | Gradle `9.8.2`, `net.fabricmc.fabric-loom` `1.19.7`, Loader `0.20.1`, Fabric API `0.169.3+26.4`, Unobfuscated official names, JDK `25.0.5.1` | Yes | Partial (Shared pure planner via `syncPurePlanner`, `verifyModJar`, server-safety check; 26.4 real-biome & mixin runtime checks pending in-game/server) | Pending | Pending | No | `377d87eac1179dc8b39c1f8c1159fb20772d597bb5cc4973de2c80b663dc7c7c` (`yggdrasil-basin-0.9.6-fabric-26.4.jar`, 203 entries) |
| **NeoForge 26.4** | Planned | NeoForge Maven confirmed `26.4.0.2-beta` .. `26.4.0.4-beta` (5 beta builds as of 10 Dec 2026) | Not started | — | — | — | No | — |
| **Forge 1.21.1 / 26.4** | Evaluated (deferred) | Forge `26.4 / 67.0.0` listed on Forge downloads; separate maintenance cost | Not started | — | — | — | No | — |

## 2. Shared Code Architecture (Tasks C–F)

- **Pure Planner (`src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths,VillageSite,OldLandingPlan}.java`):**
  - Zero Minecraft/loader imports. Compiled directly by NeoForge 1.21.1, Fabric 1.21.1, and Fabric 26.4 (`syncPurePlanner`) with zero copy-paste and zero seed drift.
- **Shared Minecraft 1.21.1 Integration (`src/main/java/forest/yggdrasil/`):**
  - Enforced by `:verifyLoaderSeparation` (0 `net.neoforged.*` or `net.fabricmc.*` imports). Shared directly by NeoForge 1.21.1 and Fabric 1.21.1.
- **Loader Adapters:**
  - NeoForge 1.21.1: `src/neoforge/java/forest/yggdrasil/{Yggdrasil,LeafColors,NeoForgeSunLeaves}.java`
  - Fabric 1.21.1: `ports/fabric-1.21.1/src/main/java/forest/yggdrasil/fabric/{YggdrasilFabric,YggdrasilFabricClient,mixin/FabricInitialSpawnMixin}.java`
  - Fabric 26.4: `ports/fabric-26.4/src/main/java/forest/yggdrasil/` (26.4 API integration overlay + Fabric 26.4 adapter; pure planner still shared from `../../src/main/java`).

## 3. Verified 1.21.1 → 26.4 API Migration Log (Fabric 26.4)

All breaking changes below were verified directly against `minecraft-merged-26.4.jar` and `fabric-api 0.169.3+26.4` bytecode:

1. **Identifiers & Registries:** `ResourceLocation` → `Identifier`; `registryAccess().registryOrThrow(...)` → `lookupOrThrow(...)`; `BlockBehaviour.Properties.setId(...)` and `Item.Properties.setId(...).useBlockDescriptionPrefix()`.
2. **Terrain Carving Hook (`TerrainMixin`):** `applyCarvers(GenerationStep.Carving)` was removed; `TerrainMixin` now injects `@At("RETURN")` on `NoiseBasedChunkGenerator.buildTerrain(...)` (runs once per chunk after vanilla noise, surface, and carving).
3. **Base Height Hook (`BaseHeightMixin`):** Injects `@At("RETURN")` on `ChunkGenerator.getFirstFreeHeight(...)`.
4. **Structure Filtering (`StructureMixin`, `StructureCheckMixin`):** `Structure.generate(...)` now returns `null` instead of `StructureStart.INVALID_START`; `StructureMixin` injects directly at `Structure.generate` RETURN, and `StructureCheckMixin` uses `HolderGetter.Provider` + `Worldgen.isOverworldGenerator`.
5. **Structure Placement & Processor:** `StructurePlacementType` / `StructureProcessorType` replaced by direct `MapCodec` registration on `BuiltInRegistries.STRUCTURE_PLACEMENT` and `BuiltInRegistries.STRUCTURE_PROCESSOR`; `StructureProcessor` is now an interface.
6. **SavedData & Maps (1.21.5+):** `ExpeditionWorldOrigin` migrated to `SavedDataType` + `Codec` preserving key `yggdrasil_world_origin` and field `version`; `ExpeditionMap` migrated to `MapItemSavedData.CODEC` with `NbtOps`.
7. **Villager Trades & Lifecycle:** `ServerWorldEvents` → `ServerLevelEvents`; `MinecraftServer.setInitialSpawn` gained 5th param `LevelLoadListener`; level 3 cartographer expedition map trade injected via `FabricVillagerTradeMixin` on `Villager.updateTrades(ServerLevel)` with duplicate-offer guard.
8. **Blocks, Fluids, Biomes, Commands, Client Tints:**
   - `ChunkPos.x`/`z`/`toLong()`/`asLong()` → `x()`/`z()`/`pack()`/`ChunkPos.pack(cx, cz)`
   - `chunk.setBlockState(..., false)` → `chunk.setBlockState(..., 0)`; `getMinBuildHeight()`/`getMaxBuildHeight()` → `getMinY()`/`getMaxY()`
   - `Fluids.FLOWING_WATER.getFlowing(level, falling)` → `Fluids.WATER.getFlowing(level)`
   - `Blocks.ORANGE_TERRACOTTA` / `LIME_BANNER` → `Blocks.DYED_TERRACOTTA.orange()` / `Blocks.BANNER.lime()`
   - `BiomeSource.getNoiseBiome(..., sampler)` → `source.createUncachedResolver(random).getNoiseBiome(...)`; `LevelChunkSection.fillBiome(...)`
   - `Registries.CONFIGURED_FEATURE` → `Registries.FEATURE`
   - `ClickEvent.SuggestCommand` / `HoverEvent.ShowText` / `Permissions.COMMANDS_GAMEMASTER`
   - Client leaves tint: `BlockColorRegistry.register(List.of(BlockTintSources.foliage()), ...)` + data-driven item model `assets/yggdrasil/items/yggdrasil_leaves.json`.
9. **Data-pack / structure NBT note for 26.4:** Shared `data/yggdrasil/` JSONs and `structure/rootbank/*.nbt` templates from 1.21.1 are packaged in the 26.4 JAR, but **have not yet been validated against the 26.4 data-pack codec loader or in-game worldgen**. Schema changes between 1.21.1 and 26.4 (e.g. biome/loot/structure JSON fields) must be audited and tested in-game before announcing 26.4 support.

## 4. Forge & NeoForge 26.4 Evaluation

- **NeoForge 26.4:** Maven API confirmed 5 beta builds (`26.4.0.2-beta` through `26.4.0.4-beta`). Recommend waiting for a non-beta NeoForge 26.4 release (or starting a separate spike branch after Fabric 26.4 in-game data-pack validation passes) so we reuse the verified 26.4 MC integration layer.
- **Forge (1.21.1 / 26.4):** Forge `26.4 / 67.0.0` exists, but adding Forge adds a third loader adapter, build pipeline, and test matrix while 1.21.1+ modpacks predominantly use NeoForge or Fabric. Recommendation: **defer Forge** until NeoForge 1.21.1 + Fabric 1.21.1 (+ Fabric 26.4) pass in-game/server testing and there is explicit player/modpack demand for Forge.

## 5. Task E Performance & Save Audit Summary (NeoForge 1.21.1)

Measured via `./gradlew.bat checkPerfAndSaveAudit --no-daemon` (Temurin `21.0.13.1`, 16 cores, 5 core seeds, real 1.21.1 biomes, 45 basins):
- `SAVE_ORIGIN_ROUNDTRIP`: `11/11` cases OK (`0.8.2`, `0.9.0`–`0.9.6`, `1.0.0`, `""`, `"abc"`), never auto-upgrades existing saves
- `CACHE_EVICTION`: `useVillages` toggle invalidates `BasinLayout.CACHE`; world unload clears `BasinLayout` + `CanopyWalk` caches (`layout_gc=true`, `tree_gc=true`)
- `SAVE_MAP_JOURNAL`: 5/5 `MapItemSavedData` and 5/5 `LecternBlockEntity` (including empty-after-removal) round-trips OK
- `PERF_COLD_LAYOUT_MS`: p50 `257.96 ms`, p95 `636.57 ms`, max `916.45 ms`
- `PERF_WARM_LAYOUT_US`: p50 `43.00 µs`, p95 `60.00 µs`, max `513.00 µs`
- `PERF_CANOPY_MS`: p50 `41.93 ms`, p95 `94.19 ms`, max `128.27 ms`
- `PERF_MAP_CHART_MS`: p50 `3.80 ms`, p95 `6.19 ms`, max `6.19 ms`
