# Yggdrasil Basin Multi-Version & Multi-Loader Port Status Matrix

Updated 11 December 2026 · Branch `feat/1.0.2-minecraft-26.4` (branched from `main` `92b2db2`).

> **Important status boundary:** Building and passing offline audits does **not** certify in-game or dedicated-server runtime behavior on 26.4. Both `1.21.1` targets are released in `1.0.1`; `Fabric 26.4` and `NeoForge 26.4` are **build-verified / offline-audited candidates ready for Phase F owner in-game and dedicated-server testing**.

## 1. Target Support Matrix (4 Core Targets)

| Target | Project / Path | Toolchain (Verified 11 Dec 2026) | Build Passed | Offline Verified | In-Game Verified | Dedicated Server | Released |
|---|---|---|---|---|---|---|---|
| **NeoForge 1.21.1** | Root (`build.gradle`) | Gradle `9.2.1`, ModDevGradle `2.0.150`, NeoForge `21.1.268`, JDK `21.0.13.1` | Yes | Yes (Layer 1/2 baseline, Boat, Canopy, Village, strict Perf/Save, JAR audit) | Prior 0.9.6 stair check | Boot/commands/reload verified | **1.0.1** (`main`) |
| **Fabric 1.21.1** | `ports/fabric-1.21.1/` | Gradle `9.8.2`, `fabric-loom-remap` `1.19.7`, Loader `0.20.1`, Fabric API `0.116.19+1.21.1`, Mojang mappings, JDK 25 (`--release 21`) | Yes | Yes (Shared Layer 1/2 core, Intermediary remap, JAR audit) | Playtested by author | Boot/commands/reload verified | **1.0.1** (`main`) |
| **Fabric 26.4** | `ports/fabric-26.4/` | Gradle `9.8.2`, `net.fabricmc.fabric-loom` `1.19.7`, Loader `0.20.1`, Fabric API `0.169.3+26.4`, Unobfuscated, JDK `25.0.5.1` | Yes | Yes (`verifyCommon26_4Separation`, `verifyModJar`, `checkDataPack26_4`: `yggdrasil:basin`, 41 pools, 3 processors, 7 loot tables, 50 `.nbt`, 5 grove features, `ExpeditionMap` & `ExpeditionWorldOrigin` CODEC, biome marking on chunks inside and outside a basin; 11 loader tests) | Pending (Phase F) | Pending (Phase F) | No (`1.0.2` candidate) |
| **NeoForge 26.4** | `ports/neoforge-26.4/` | Gradle `9.2.1`, ModDevGradle `2.0.150`, NeoForge `26.4.0.16-beta` (`MDK-26.4-ModDevGradle`), Unobfuscated, JDK `25.0.5.1` | Yes | Yes (`verifyCommon26_4Separation`, `verifyModJar`, built JAR decoded cleanly by `checkDataPack26_4`, now run by CI; 11 loader tests) | Pending (Phase F) | Pending (Phase F) | No (`1.0.2` candidate, NeoForge Beta) |

## 2. Shared Code Architecture (Phases A–D)

- **Single Pure Planner (`src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths,VillageSite,OldLandingPlan}.java`):**
  - Zero Minecraft/loader imports. Compiled directly by all 4 targets (`syncPurePlanner` for 26.4) so seed/layout math never drifts across versions or loaders.
- **Shared Minecraft 1.21.1 Integration (`src/main/java/`):**
  - Enforced by `:verifyLoaderSeparation` (0 NeoForge/Fabric imports). Shared by NeoForge 1.21.1 and Fabric 1.21.1.
- **Shared Minecraft 26.4 Integration (`ports/common-26.4/`):**
  - Enforced by `:verifyCommon26_4Separation` (0 NeoForge/Fabric imports). Holds MC 26.4 `Worldgen` (16×16×16 per-block `fillBiome` with `!anyBiome` skip guard), `WorldTree`, `CanopyWalk`, `OldLanding`, `RiverJournal`, `ExpeditionMap`, `ExpeditionWorldOrigin`, `SunLeaves`, `BasinVillagePlacement`, `SwapBlockProcessor`, `YggdrasilCommon`, 5 shared mixins, MC 26.4 `basin.json` + 3 `processor_list` overrides + `items/yggdrasil_leaves.json`, and shared `DataPackCheck26_4.java`.
- **Loader Adapters:**
  - NeoForge 1.21.1: `src/neoforge/java/`
  - Fabric 1.21.1: `ports/fabric-1.21.1/src/main/`
  - Fabric 26.4: `ports/fabric-26.4/src/main/` (`YggdrasilFabric`, `YggdrasilFabricClient`, `FabricInitialSpawnMixin`, `FabricVillagerTradeMixin`)
  - NeoForge 26.4: `ports/neoforge-26.4/src/main/` (`Yggdrasil`, `LeafColors`, `NeoForgeSunLeaves`, `NeoForgeVillagerTradeMixin`)

## 3. Candidate JARs

Built on Windows from the working copy after the review fixes (`mod_version=1.0.1`, not yet bumped for release).

| Target | Built candidate JAR | Entries | Bytecode | SHA-256 |
|---|---|---|---|---|
| **Fabric 26.4** | `ports/fabric-26.4/build/libs/yggdrasil-basin-1.0.1-fabric-26.4.jar` | 205 | Java 25 (69) | `4648a7688d29e7e573ce1a10c0b503537be7c20292ee9374e9adf3d761ee0e72` |
| **NeoForge 26.4** | `ports/neoforge-26.4/build/libs/yggdrasil-basin-1.0.1-neoforge-26.4.jar` | 205 | Java 25 (69) | `949745eec53717b1ba3f1414405967d8d7107d92205c22026c14d35c5d87cc36` |

A CI build has different hashes: this checkout uses `core.autocrlf=true`, so text resources are packed with CRLF
line endings on Windows and LF on Linux. Compare release JARs against a build made the same way.

- **1.21.1:** `src/` is unchanged against `main`; the root and Fabric 1.21.1 builds still pass.
- **26.4 data audit (both JARs):** `yggdrasil:basin` biome, 41 template pools, 3 processor lists, 7 loot tables, 50 `.nbt` templates, 5 grove features, `ExpeditionMap` and `ExpeditionWorldOrigin` codecs, cache eviction.

## 4. Review fixes (11 December 2026)

Loader tests run in both ports with `./gradlew build`. They load the game's classes with the mixins applied, but they
are **not** a game or server start.

| Fix | Result |
|---|---|
| Mixin application test | All handlers applied on both loaders. A deliberately wrong target fails the test. |
| World origin of 1.21.1 saves | The flat `data/yggdrasil_world_origin.dat` is read once and copied to `yggdrasil:world_origin`; the old file is not changed. A missing or unreadable record keeps the old rules. |
| `buildTerrain` without a region | No crash; reported once with the caller. Whether it ever happens is still unknown. |
| Height on the rim berm | `getFirstOccupiedHeight` is one below `getFirstFreeHeight` on 40 raised points, so no second hook. |
| Structure checks without a registry access | Fall back to the Overworld registries. |
| Cartographer map trade | One routine for both loaders, tested on real offer lists. |
| CI | The NeoForge JAR's data is checked too; the biome skip path is tested. |

## 5. In-game and server checks for the owner (not done)

Run each on Fabric 26.4 and on NeoForge 26.4. Use **copies** of old worlds.

| Try | Expect |
|---|---|
| Start a dedicated server and a client | No mixin errors in the log |
| New world, visit a basin | Tree, grass, waterfalls and the three town sizes; no "without a world region" log |
| Leave, rejoin, visit another basin | Same generation rules as before |
| A **copy** of a 1.21.1 world created with 1.0.1 | Log says the world was created with 1.0.1; half-generated basins join up cleanly |
| `/locate structure #yggdrasil:rootbank` | A town really is there |
| Ruined portals or structures near a basin rim | Standing on the ground, not buried |
| `/place structure minecraft:village_plains` inside and outside a basin | Note the result: the 26.4 filter hooks `Structure.generate`, so it may also block this command; 1.21.1 did not |
| A cartographer at level 3 | Some sell the basin map, and it opens |
