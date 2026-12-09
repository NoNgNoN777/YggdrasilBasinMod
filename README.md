# Yggdrasil Basin

Explore vast sunken basins beneath a giant world tree, with glowing roots, cliffside waterfalls and Rootbank river-port towns.

**Minecraft Java 1.21.1 · NeoForge 21.1.268+ (21.1.x) · Java 21**

[Download 0.9.6](release/yggdrasil-basin-0.9.6.jar) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin)

## Features in 0.9.6

- 28 basin variants and three giant tree crown shapes.
- Natural cliff transitions, walking routes, creeks and coastal waterfalls; wide sea falls reach 40–96 blocks where the coastline allows.
- Rootbank markets, craft towns and ports with a merchant manor or archive.
- Cartographer maps, river journals, old docks and abandoned landings.
- Lantern-lit Canopy Walks with 6×6 lookouts where terrain allows.
- River docks with widened boating water, guild banners, reward containers and English/Thai lore books.
- Strongholds beneath excavated basin terrain are lowered to help preserve access to the End.

## Install

1. Install Minecraft Java 1.21.1 with NeoForge 21.1.268 or newer within 21.1.x.
2. Download [0.9.6](release/yggdrasil-basin-0.9.6.jar). Put the JAR in the instance's `mods` folder and keep only one Yggdrasil Basin JAR.
3. Use a **new world** with Generate Structures enabled for Rootbank towns. Install the mod on both client and server for multiplayer.

This is not a Fabric or Forge build. Existing chunks do not regenerate; mixing world-generation versions can produce abrupt borders. Compatibility with Distant Horizons and other world-generation mods is not yet confirmed for this release.

## Find a basin in 0.9.6

- `/yggdrasil locate` shows the nearest tree and its planned village, when present. Requires permission level 2 (OP or singleplayer cheats).
- `/locate structure #yggdrasil:rootbank` finds a Rootbank village.
- Download the repository and open [the concept gallery and seed finder](concept/new-basin-concepts.html#tools) locally. Concept renders are not gameplay screenshots.

## Release status

The 0.9.6 build passed offline checks. Dedicated-server gameplay and compatibility with other terrain mods remain unverified.

[Changelog](CHANGELOG.md) · [Installation file and checksum](release/README.md) · [Report a bug](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues)

## Development

Back up your save before updating. Start a new world with Generate Structures enabled for the full experience. Existing worlds retain their original generation rules, including the previous walk design in 0.9.5 worlds.

Run `./build.ps1` from the repository root with PowerShell and a configured JDK 21 and NeoForge installation. It produces `build/yggdrasil-basin-0.9.6.jar`, not a new file in `release/`.

See [build and verification](docs/DEVELOPMENT.md), [0.9.4 test handoff](docs/TESTING.md), and [CurseForge publishing checklist](docs/PUBLISHING.md).

| Folder | Contents |
| --- | --- |
| `src/` | NeoForge mod source and runtime resources |
| `tools/` | Offline checks, data generators and manually launched QA tools |
| `concept/` | Design gallery, local seed finder and concept renders |
| `docs/` | Current guidance, review reports and historical plans |
| `release/` | Installable mod JAR, checksum and release notes |
| `build/` | Ignored local compilation output and QA instances |

License: [All Rights Reserved](LICENSE). Third-party notices are in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
