# Yggdrasil Basin Multi-Version & Multi-Loader Port Status Matrix

Updated 11 December 2026 · Branch `feat/1.0.2-minecraft-26.4` (branched from `main` `92b2db2`).

> **Important status boundary:** Building and passing offline audits does **not** certify in-game or dedicated-server runtime behavior on 26.4. Both `1.21.1` targets are released in `1.0.1`; `Fabric 26.4` and `NeoForge 26.4` are **build-verified / offline-audited candidates ready for Phase F owner in-game and dedicated-server testing**.

## 1. Target Support Matrix (4 Core Targets)

| Target | Project / Path | Toolchain (Verified 11 Dec 2026) | Build Passed | Offline Verified | In-Game Verified | Dedicated Server | Released |
|---|---|---|---|---|---|---|---|
| **NeoForge 1.21.1** | Root (`build.gradle`) | Gradle `9.2.1`, ModDevGradle `2.0.150`, NeoForge `21.1.268`, JDK `21.0.13.1` | Yes | Yes (Layer 1/2 baseline, Boat, Canopy, Village, strict Perf/Save, JAR audit) | Prior 0.9.6 stair check | Boot/commands/reload verified | **1.0.1** (`main`) |
| **Fabric 1.21.1** | `ports/fabric-1.21.1/` | Gradle `9.8.2`, `fabric-loom-remap` `1.19.7`, Loader `0.20.1`, Fabric API `0.116.19+1.21.1`, Mojang mappings, JDK 25 (`--release 21`) | Yes | Yes (Shared Layer 1/2 core, Intermediary remap, JAR audit) | Playtested by author | Boot/commands/reload verified | **1.0.1** (`main`) |
| **Fabric 26.4** | `ports/fabric-26.4/` | Gradle `9.8.2`, `net.fabricmc.fabric-loom` `1.19.7`, Loader `0.20.1`, Fabric API `0.169.3+26.4`, Unobfuscated, JDK `25.0.5.1` | Yes | Yes (`verifyCommon26_4Separation`, `verifyModJar`, `checkDataPack26_4`: `yggdrasil:basin`, 41 pools, 3 processors, 7 loot tables, 50 `.nbt`, 5 grove features, `ExpeditionMap` & `ExpeditionWorldOrigin` CODEC, 10k trade parity sim, 400-chunk biome mark benchmark) | Pending (Phase F) | Pending (Phase F) | No (`1.0.2` candidate) |
| **NeoForge 26.4** | `ports/neoforge-26.4/` | Gradle `9.2.1`, ModDevGradle `2.0.150`, NeoForge `26.4.0.16-beta` (`MDK-26.4-ModDevGradle`), Unobfuscated, JDK `25.0.5.1` | Yes | Yes (`verifyCommon26_4Separation`, `verifyModJar`, built JAR decoded cleanly by `checkDataPack26_4`) | Pending (Phase F) | Pending (Phase F) | No (`1.0.2` candidate, NeoForge Beta) |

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

## 3. Phase E Offline Regression & Built JAR Summary

| Target | Built Candidate JAR (Current `mod_version=1.0.1` pre-Phase G) | Entries | Bytecode | SHA-256 |
|---|---|---|---|---|
| **NeoForge 1.21.1** | `build/libs/yggdrasil-basin-1.0.1.jar` | 200 | Java 21 (65) | `930996c37f9f32f10601c1ec75c34c4e17c88c3fba1b59f52979253c50d4e209` |
| **Fabric 1.21.1** | `ports/fabric-1.21.1/build/libs/yggdrasil-basin-1.0.1-fabric-1.21.1.jar` | 201 | Java 21 (65) | `71e7f1ba7e296e70cf9afe2fa26b024aba9bbfabe5bd789cf222d39ae234023d` |
| **Fabric 26.4** | `ports/fabric-26.4/build/libs/yggdrasil-basin-1.0.1-fabric-26.4.jar` | 203 | Java 25 (69) | `a24d421c120459835e1e63018db50ca0dc1081ba1f36d00b28578581bb8be3e3` |
| **NeoForge 26.4** | `ports/neoforge-26.4/build/libs/yggdrasil-basin-1.0.1-neoforge-26.4.jar` | 203 | Java 25 (69) | `8f17a904427c71beb7617a07bc793e6549364bd4ff040421ece553dcacd3002a` |

- **1.21.1 Baselines & Audits:** Layer 1 planner (`0cd79051...`), Layer 2 integration (`5f57ab00...`), Boat Passage (`54/98`), Canopy (`44/125`), Offline Village (`41` pools, `50` templates, `10` villages, `9` strongholds), `PerfAndSaveAudit` (`origin=11`, `cache=0`, `GC=3/3`, `map=5/5`, `lectern=5/5`).
- **26.4 Codecs & Audits (both Fabric 26.4 & NeoForge 26.4 JARs):** `yggdrasil:basin` biome, `41` template pools, `3` processor lists, `7` loot tables, `50` `.nbt` templates, `5` grove features, `ExpeditionMap` CODEC round-trip, `ExpeditionWorldOrigin` CODEC (`11/11`), `BasinLayout`/`CanopyWalk` cache eviction, 10,000-trial trade parity (`49.37%`), and 400-chunk 16×16×16 biome-column mark (`p50=23–25 µs`, `p95=28–29 µs`, `max=60–65 µs`).
