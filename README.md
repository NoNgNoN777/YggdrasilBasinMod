# Yggdrasil Basin

A Minecraft world-generation mod that carves deep sunken basins beneath giant world trees—complete with glowing root systems, cliffside waterfalls, and Rootbank river towns tucked along the water.

**Minecraft Java 1.21.1 (Java 21) & 26.4 (Java 25) · NeoForge & Fabric**

**1.21.1:** [NeoForge](release/yggdrasil-basin-1.1.0.jar) · [Fabric](release/yggdrasil-basin-1.1.0-fabric-1.21.1.jar) | **26.4:** [Fabric](release/yggdrasil-basin-1.1.0-fabric-26.4.jar) · [NeoForge](release/yggdrasil-basin-1.1.0-neoforge-26.4.jar) | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin) · [Changelog](CHANGELOG.md)

## What's inside

- **Sunken basins & giant trees:** 28 basin shapes paired with three giant canopy styles, natural cliff transitions, creeks with salmon, and coastal waterfalls (wide sea falls can stretch 40–96 blocks where the shore allows).
- **Heartwood labyrinth & Yggdrasil wood (1.1.0+):** A 10-floor dungeon carved inside each giant trunk with a flush 1×2 hidden bark piston door, ring corridors, 8 Trial Spawner fight rooms, 3 secret rooms behind mangrove-root curtains, bubble lifts, Root Keys, and an underground Vault Hall. Trunks use fire-resistant Yggdrasil wood (excluded from `#minecraft:logs` so tree-felling mods leave the world tree intact).
- **Rootbank river towns:** Market towns, craft towns, and river ports with widened boating channels, docks, guild banners, reward chests, merchant manors or archives, and English/Thai lore books.
- **Expeditions & Canopy Walks:** Trade with journeyman cartographers for a chance at an expedition map, follow river journals and lanterns to old docks or abandoned warehouses, and climb lantern-lit Canopy Walks winding up the roots and trunk to a 6×6 lookout.
- **Stronghold protection:** Strongholds that generate under dug-out basin terrain are lowered deeper underground so End portals stay intact, and trees sitting too close to a stronghold skip Heartwood/Canopy Walk carving.
- **Same worldgen planner across all 4 targets:** All four builds (NeoForge 1.21.1, Fabric 1.21.1, Fabric 26.4, and NeoForge 26.4) share the exact same pure world-generation planner, so the same seed places the same basins, giant trees, and styles across loaders. *(Actual town sites can still vary between 1.21.1 and 26.4 where vanilla biome layouts differ.)*

## Installing

1. Set up one of the supported targets:
   - **Minecraft Java 1.21.1 (Java 21):** NeoForge `21.1.268+` (21.1.x), or Fabric Loader `0.20.1+` with Fabric API for `1.21.1`.
   - **Minecraft Java 26.4 (Java 25):** Fabric Loader `0.20.1+` with Fabric API for `26.4`, or NeoForge `26.4.0.16-beta+`.
2. Download the matching `1.1.0` JAR from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin) or from `release/` ([NeoForge 1.21.1](release/yggdrasil-basin-1.1.0.jar) / [Fabric 1.21.1](release/yggdrasil-basin-1.1.0-fabric-1.21.1.jar) / [Fabric 26.4](release/yggdrasil-basin-1.1.0-fabric-26.4.jar) / [NeoForge 26.4](release/yggdrasil-basin-1.1.0-neoforge-26.4.jar)), and place it in your `mods` folder. Make sure only one copy of Yggdrasil Basin is installed.
3. Start a **new world** with **Generate Structures** turned on to get Heartwood, Rootbank towns, Canopy Walks, and expedition features. For multiplayer, install the same version on both client and server.

> **Removing the mod from a 1.1.0 world deletes the world tree trunk**, because it is built from the mod's own wood.

> **Upgrading an existing world?** Back up your save first. Existing chunks won't regenerate, and older worlds (`1.0.1` and earlier) automatically keep their original generation rules and dark-oak trunks instead of switching mid-save. Compatibility with Distant Horizons and other terrain mods hasn't been verified yet.

## Finding a basin

- `/yggdrasil locate` — prints the coordinates and a clickable teleport view for the nearest world tree and its town, if it has one (requires OP / cheats).
- `/locate structure #yggdrasil:rootbank` — locates the nearest Rootbank settlement.
- **Local seed finder:** clone or download this repo and open [concept/new-basin-concepts.html](concept/new-basin-concepts.html#tools) in a browser. *(The renders on that page are concept art, not in-game screenshots.)*

## 1.1.0 testing & build status

| Build | Requirements | CI & Offline Checks | In-Game & Server Notes |
| --- | --- | --- | --- |
| **NeoForge 1.21.1** | NeoForge `21.1.268+`, Java 21 | Passing on GitHub Actions (build, JAR audit, baselines, 100-basin `HeartwoodWalkCheck`, boat/canopy/village/save checks) | Playtested in-game by the author; Dedicated Server verified (Heartwood `.mca`, secret door redstone, 14 loot tables, reload, and `1.0.1 → 1.1.0` save upgrade) |
| **Fabric 1.21.1** | Fabric Loader `0.20.1+`, Fabric API `1.21.1`, Java 21 | Passing on GitHub Actions (build, Intermediary remap, JAR audit) | Playtested in-game by the author; Dedicated Server verified (Heartwood `.mca`, secret door redstone, 14 loot tables, and reload) |
| **Fabric 26.4** | Fabric Loader `0.20.1+`, Fabric API `0.169.3+26.4`, Java 25 | Passing on GitHub Actions (build, 25 JUnit tests incl. redstone simulator, `DataPackCheck26_4`, JAR audit) | Playtested in-game by the author; Dedicated Server verified (Heartwood `.mca`, secret door redstone, 14 loot tables, reload, and `1.0.1 → 1.1.0` save upgrade) |
| **NeoForge 26.4** | NeoForge `26.4.0.16-beta+`, Java 25 | Passing on GitHub Actions (build, 25 JUnit tests incl. redstone simulator, `DataPackCheck26_4`, JAR audit) | Playtested in-game by the author; Dedicated Server verified (Heartwood `.mca`, secret door redstone, 14 loot tables, and reload) |

Older `1.0.1` and `0.9.6` release files are kept in [release/](release/README.md) with their checksums in [SHA256SUMS.txt](release/SHA256SUMS.txt).

## Building from source

No local Minecraft installation is needed—both loaders build from a fresh checkout using their Gradle wrappers:

- **NeoForge 1.21.1 (JDK 21):** `./gradlew build verifyLoaderSeparation verifyModJar` (or `./build.ps1` on Windows PowerShell)
- **Fabric 1.21.1 (JDK 25 targeting Java 21 bytecode):** `cd ports/fabric-1.21.1 && ./gradlew build verifyModJar`
- **Fabric 26.4 (JDK 25):** `cd ports/fabric-26.4 && ./gradlew check`
- **NeoForge 26.4 (JDK 25):** `cd ports/neoforge-26.4 && ./gradlew check`

More details are in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) and [docs/baseline/BASELINE-0.9.6.md](docs/baseline/BASELINE-0.9.6.md).

## Repository layout

- `src/main/` — shared Minecraft 1.21.1 mod core, pure worldgen planner, and resources
- `src/neoforge/` — NeoForge 1.21.1 entrypoint and client hooks
- `ports/fabric-1.21.1/` — Fabric 1.21.1 adapter and Loom build
- `ports/common-26.4/` — shared Minecraft 26.4 integration, mixins, data pack overrides, and JUnit/data-pack tests
- `ports/fabric-26.4/` — Fabric 26.4 adapter and Loom build
- `ports/neoforge-26.4/` — NeoForge 26.4 adapter and ModDevGradle build
- `tools/` — offline baseline, save/cache, boat, canopy, and village checks
- `concept/` — design notes, concept renders, and local seed finder
- `docs/` — development docs, baseline reports, and CurseForge changelogs
- `release/` — packaged mod JARs and SHA-256 checksums

---

[Report a bug](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues) · License: [All Rights Reserved](LICENSE) · [Third-party notices](THIRD-PARTY-NOTICES.md)
