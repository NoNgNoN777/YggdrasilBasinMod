# Yggdrasil Basin

Explore vast sunken basins beneath a giant world tree, with glowing roots, cliffside waterfalls and Rootbank river-port towns.

**0.8.2 · Beta candidate · Minecraft Java 1.21.1 · NeoForge 21.1.268+ (21.1.x) · Java 21**

## Features

- 28 basin variants and three giant tree crown shapes.
- Natural cliff transitions, walking routes, creeks and coastal waterfalls; wide sea falls reach 40–96 blocks where the coastline allows.
- Rootbank towns with 16–20 homes, a trade hall, market, warehouse and a merchant manor or archive.
- River docks with widened boating water, guild banners, reward containers and English/Thai lore books.
- Strongholds beneath excavated basin terrain are lowered to help preserve access to the End.

## Install

1. Install Minecraft Java 1.21.1 with NeoForge 21.1.268 or newer within 21.1.x.
2. Put [yggdrasil-basin-0.8.2.jar](release/yggdrasil-basin-0.8.2.jar) in the instance's `mods` folder. Keep only one Yggdrasil Basin JAR.
3. Use a **new world** with Generate Structures enabled for Rootbank towns. Install the mod on both client and server for multiplayer.

This is not a Fabric or Forge build. Existing chunks do not regenerate; mixing world-generation versions can produce abrupt borders. Compatibility with Distant Horizons and other world-generation mods is not yet confirmed for this release.

## Find a basin

- `/yggdrasil locate` shows the nearest tree and its planned village, when present. Requires permission level 2 (OP or singleplayer cheats).
- `/locate structure yggdrasil:rootbank_village` finds a Rootbank village.
- Download the repository and open [the concept gallery and seed finder](concept/new-basin-concepts.html#tools) locally. Concept renders are not gameplay screenshots.

## Release status

Build and offline checks pass. The latest review checked 30 villages across three real-biome seeds; template checks cover staircases, upper-floor lighting and generated NBT. Full gameplay, villager AI, fluid updates, raids, FPS and dedicated-server behaviour remain unverified. In-game testing is deferred to the owner; no game is launched automatically.

[Changelog](CHANGELOG.md) · [Installation file and checksum](release/README.md) · [Report a bug](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues)

## Development

See [build and verification](docs/DEVELOPMENT.md), [test handoff](docs/TESTING.md), and [CurseForge publishing checklist](docs/PUBLISHING.md).

| Folder | Contents |
| --- | --- |
| `src/` | NeoForge mod source and runtime resources |
| `tools/` | Offline checks, data generators and manually launched QA tools |
| `concept/` | Design gallery, local seed finder and concept renders |
| `docs/` | Current guidance, review reports and historical plans |
| `release/` | Installable mod JAR, checksum and release notes |
| `build/` | Ignored local compilation output and QA instances |

License: [All Rights Reserved](LICENSE). Third-party notices are in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
