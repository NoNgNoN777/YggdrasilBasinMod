# Yggdrasil Basin

Explore vast sunken basins beneath a giant world tree, with glowing roots, cliffside waterfalls and Rootbank river-port towns.

**Minecraft Java 1.21.1 · NeoForge 21.1.268+ (21.1.x) & Fabric (Loader 0.20.1+ + Fabric API) · Java 21**

[Download 1.0.1 (NeoForge 1.21.1)](release/yggdrasil-basin-1.0.1.jar) · [Download 1.0.1 (Fabric 1.21.1)](release/yggdrasil-basin-1.0.1-fabric-1.21.1.jar) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin)

## Supported targets in 1.0.1

| Target | Loader / Requirements | Build & Offline QA | In-Game Status | Dedicated Server |
| --- | --- | --- | --- | --- |
| **Minecraft 1.21.1 — NeoForge** | NeoForge `21.1.268+` (`21.1.x`), Java 21 | Passed (Layer 1/2 baseline, Canopy, Boat, Perf/Save, JAR audit) | Prior 0.9.6 stair check only | Unverified |
| **Minecraft 1.21.1 — Fabric** | Fabric Loader `0.20.1+`, Fabric API (`1.21.1`), Java 21 | Passed (Shared core, Intermediary remap, JAR audit) | Playtested by author (limited coverage) | Unverified |

> Existing 0.9.6 release files remain preserved in `release/` for reference.

## Features in 1.0.1

- Full feature parity between NeoForge 1.21.1 and Fabric 1.21.1 on a shared world-generation core.
- 28 basin variants and three giant tree crown shapes.
- Natural cliff transitions, walking routes, creeks and coastal waterfalls; wide sea falls reach 40–96 blocks where the coastline allows.
- Rootbank markets, craft towns and ports with a merchant manor or archive.
- Cartographer maps, river journals, old docks and abandoned landings.
- Lantern-lit Canopy Walks with 6×6 lookouts where terrain allows.
- River docks with widened boating water, guild banners, reward containers and English/Thai lore books.
- Strongholds beneath excavated basin terrain are lowered to help preserve access to the End.
- Clean world-unload cache eviction and `Generate Structures` toggle cache invalidation.

## Install

1. Install **Minecraft Java 1.21.1** with **Java 21** and either:
   - **NeoForge 21.1.268+** (`21.1.x`), or
   - **Fabric Loader 0.20.1+** with **Fabric API for 1.21.1**.
2. Download the matching 1.0.1 JAR from `release/` (`yggdrasil-basin-1.0.1.jar` for NeoForge or `yggdrasil-basin-1.0.1-fabric-1.21.1.jar` for Fabric). Put only **one** Yggdrasil Basin JAR in the instance's `mods` folder.
3. Use a **new world** with Generate Structures enabled for Rootbank towns. Install the mod on both client and server for multiplayer.

Existing chunks do not regenerate; mixing world-generation versions can produce abrupt borders. Compatibility with Distant Horizons and other world-generation mods is not yet confirmed for this release.

## Find a basin

- `/yggdrasil locate` shows the nearest tree and its planned village, when present. Requires permission level 2 (OP or singleplayer cheats).
- `/locate structure #yggdrasil:rootbank` finds a Rootbank village.
- Download the repository and open [the concept gallery and seed finder](concept/new-basin-concepts.html#tools) locally. Concept renders are not gameplay screenshots.

## Release status

Both 1.0.1 builds passed offline build, baseline, save/cache, and JAR audits. Fabric 1.21.1 was playtested in-game by the author, though exhaustive runtime coverage, dedicated-server gameplay, and compatibility with other terrain mods remain unverified.

[Changelog](CHANGELOG.md) · [Installation files and checksums](release/README.md) · [Report a bug](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues)

## Development

Back up your save before updating. Start a new world with Generate Structures enabled for the full experience. Existing worlds retain their original generation rules, including the previous walk design in 0.9.5 worlds.

- **NeoForge 1.21.1 (JDK 21):** `./gradlew build verifyLoaderSeparation verifyModJar` (or `./build.ps1` on Windows PowerShell).
- **Fabric 1.21.1 (JDK 25 compiling Java 21 bytecode):** `cd ports/fabric-1.21.1 && ./gradlew build verifyModJar`.

See [build and verification](docs/DEVELOPMENT.md), [0.9.6 baseline report](docs/baseline/BASELINE-0.9.6.md), and [CurseForge publishing checklist](docs/PUBLISHING.md).

| Folder | Contents |
| --- | --- |
| `src/main/` | Loader-neutral Minecraft 1.21.1 mod core, pure planner, and shared resources |
| `src/neoforge/` | NeoForge 1.21.1 loader adapter |
| `ports/fabric-1.21.1/` | Fabric 1.21.1 loader adapter and Loom build |
| `tools/` | Offline baseline, save/cache, boat, canopy, and village verification tools |
| `concept/` | Design gallery, local seed finder and concept renders |
| `docs/` | Current guidance, review reports and historical plans |
| `release/` | Installable mod JARs, checksums and release notes |
| `build/` | Ignored local compilation output and QA instances |

License: [All Rights Reserved](LICENSE). Third-party notices are in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
