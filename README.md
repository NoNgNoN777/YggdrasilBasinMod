# Yggdrasil Basin

Explore vast sunken basins beneath a giant world tree, with glowing roots, cliffside waterfalls and Rootbank river-port towns.

**Minecraft Java 1.21.1 · NeoForge 21.1.268+ (21.1.x) · Java 21**

- **Public release: 0.8.2.** [Download on CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin/files/10107821). The JAR in `release/` is also 0.8.2.
- **Development source (`main`): 0.9.4.** Merged for development and testing. There is no published 0.9.4 JAR; [build it from source](#development) to try it.

## Features in 0.8.2

- 28 basin variants and three giant tree crown shapes.
- Natural cliff transitions, walking routes, creeks and coastal waterfalls; wide sea falls reach 40–96 blocks where the coastline allows.
- Rootbank towns with 16–20 homes, a trade hall, market, warehouse and a merchant manor or archive.
- River docks with widened boating water, guild banners, reward containers and English/Thai lore books.
- Strongholds beneath excavated basin terrain are lowered to help preserve access to the End.

## Install

1. Install Minecraft Java 1.21.1 with NeoForge 21.1.268 or newer within 21.1.x.
2. Download **0.8.2** [from CurseForge](https://www.curseforge.com/minecraft/mc-mods/yggdrasil-basin/files/10107821) or use the [repository JAR](release/yggdrasil-basin-0.8.2.jar). Put the JAR in the instance's `mods` folder and keep only one Yggdrasil Basin JAR.
3. Use a **new world** with Generate Structures enabled for Rootbank towns. Install the mod on both client and server for multiplayer.

This is not a Fabric or Forge build. Existing chunks do not regenerate; mixing world-generation versions can produce abrupt borders. Compatibility with Distant Horizons and other world-generation mods is not yet confirmed for this release.

## Find a basin in 0.8.2

- `/yggdrasil locate` shows the nearest tree and its planned village, when present. Requires permission level 2 (OP or singleplayer cheats).
- `/locate structure yggdrasil:rootbank_village` finds a Rootbank village.
- Download the repository and open [the concept gallery and seed finder](concept/new-basin-concepts.html#tools) locally. Concept renders are not gameplay screenshots.

## Release status

**0.8.2 release:** The build and offline checks passed, including 30 villages across three real-biome seeds. Template checks cover staircases, upper-floor lighting and generated NBT. Full gameplay and dedicated-server behaviour remain unverified.

[Changelog](CHANGELOG.md) · [Installation file and checksum](release/README.md) · [Report a bug](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues)

## Development

**0.9.4 development:** Rootbank Expeditions adds cartographer maps, old landings, river journals, canopy walks, three town sizes and abandoned landings. New world-generation features depend on the version the world was created with. To try the full 0.9.4 layout, use a fresh test world with Generate Structures enabled. Back up existing saves before upgrading.

Run `./build.ps1` from the repository root with PowerShell and a configured JDK 21 and NeoForge installation. It produces `build/yggdrasil-basin-0.9.4.jar`, not a new file in `release/`. Preview CI passed for the 0.8.2 and 0.9.4 world-generation rules; these checks do not replace in-game testing.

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
