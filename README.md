# Yggdrasil Basin

A Minecraft world-generation mod that carves deep sunken basins beneath giant world trees—complete with glowing root systems, cliffside waterfalls, and Rootbank river towns tucked along the water.

**Minecraft Java 1.21.1 · NeoForge & Fabric · Java 21**

[Download 1.0.1 for NeoForge](release/yggdrasil-basin-1.0.1.jar) · [Download 1.0.1 for Fabric](release/yggdrasil-basin-1.0.1-fabric-1.21.1.jar) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin) · [Changelog](CHANGELOG.md)

## What's inside

- **Sunken basins & giant trees:** 28 basin shapes paired with three giant canopy styles, natural cliff transitions, creeks, and coastal waterfalls (wide sea falls can stretch 40–96 blocks where the shore allows).
- **Rootbank river towns:** Market towns, craft towns, and river ports with widened boating channels, docks, guild banners, reward chests, merchant manors or archives, and English/Thai lore books.
- **Expeditions & Canopy Walks:** Trade with journeyman cartographers for a chance at an expedition map, follow river journals and lanterns to old docks or abandoned warehouses, and climb lantern-lit Canopy Walks winding up the roots and trunk to a 6×6 lookout.
- **Stronghold protection:** Strongholds that generate under dug-out basin terrain are lowered deeper underground so End portals stay intact.
- **Same worldgen on both loaders:** NeoForge 1.21.1 and Fabric 1.21.1 share the exact same world-generation planner, so the same seed produces the same basins, trees, and towns on either loader.

## Installing

1. Set up **Minecraft Java 1.21.1** on **Java 21** with either:
   - **NeoForge** `21.1.268+` (21.1.x), or
   - **Fabric Loader** `0.20.1+` and **Fabric API** for `1.21.1`.
2. Download the matching `1.0.1` JAR from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin) or from `release/` ([NeoForge](release/yggdrasil-basin-1.0.1.jar) / [Fabric](release/yggdrasil-basin-1.0.1-fabric-1.21.1.jar)), and place it in your `mods` folder. Make sure only one copy of Yggdrasil Basin is installed.
3. Start a **new world** with **Generate Structures** turned on to get Rootbank towns, Canopy Walks, and expedition features. For multiplayer, install the same version on both client and server.

> **Upgrading an existing world?** Back up your save first. Existing chunks won't regenerate, and older worlds automatically keep their original generation rules instead of switching mid-save. Compatibility with Distant Horizons and other terrain mods hasn't been verified yet.

## Finding a basin

- `/yggdrasil locate` — prints the coordinates and a clickable teleport view for the nearest world tree and its town, if it has one (requires OP / cheats).
- `/locate structure #yggdrasil:rootbank` — locates the nearest Rootbank settlement.
- **Local seed finder:** clone or download this repo and open [concept/new-basin-concepts.html](concept/new-basin-concepts.html#tools) in a browser. *(The renders on that page are concept art, not in-game screenshots.)*

## 1.0.1 testing & build status

| Build | Requirements | CI & Offline Checks | In-Game & Server Notes |
| --- | --- | --- | --- |
| **NeoForge 1.21.1** | NeoForge `21.1.268+`, Java 21 | Passing on GitHub Actions (build, JAR audit, baselines, boat/canopy/village/save checks) | Dedicated server boot, commands, and world reload verified; full multiplayer gameplay not yet tested |
| **Fabric 1.21.1** | Fabric Loader `0.20.1+`, Fabric API `1.21.1`, Java 21 | Passing on GitHub Actions (build, Intermediary remap, JAR audit) | Playtested in-game by the author; dedicated server boot, commands, and reload verified; full multiplayer coverage not yet tested |

Older `0.9.6` release files are kept in [release/](release/README.md) with their checksums in [SHA256SUMS.txt](release/SHA256SUMS.txt).

## Building from source

No local Minecraft installation is needed—both loaders build from a fresh checkout using their Gradle wrappers:

- **NeoForge 1.21.1 (JDK 21):** `./gradlew build verifyLoaderSeparation verifyModJar` (or `./build.ps1` on Windows PowerShell)
- **Fabric 1.21.1 (JDK 25 targeting Java 21 bytecode):** `cd ports/fabric-1.21.1 && ./gradlew build verifyModJar`

More details are in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) and [docs/baseline/BASELINE-0.9.6.md](docs/baseline/BASELINE-0.9.6.md).

## Repository layout

- `src/main/` — shared Minecraft 1.21.1 mod core, pure worldgen planner, and resources
- `src/neoforge/` — NeoForge 1.21.1 entrypoint and client hooks
- `ports/fabric-1.21.1/` — Fabric 1.21.1 adapter and Loom build
- `tools/` — offline baseline, save/cache, boat, canopy, and village checks
- `concept/` — design notes, concept renders, and local seed finder
- `docs/` — development docs, baseline reports, and CurseForge changelogs
- `release/` — packaged mod JARs and SHA-256 checksums

---

[Report a bug](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues) · License: [All Rights Reserved](LICENSE) · [Third-party notices](THIRD-PARTY-NOTICES.md)
