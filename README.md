# Yggdrasil Basin

NeoForge mod for Minecraft 1.21.1 (NeoForge 21.1.268): sunken Overworld basins, each built around one giant world tree.

Design notes: [DESIGN-HANDOFF.md](DESIGN-HANDOFF.md)

[Latest progress and home playtest checklist (Thai)](HOME-TEST-HANDOFF.md)

[CurseForge release plan (Thai)](RELEASE-PLAN.md)

[Rootbank village plan for 0.6.x (Thai)](VILLAGE-PLAN.md)

[Rootbank river town plan and 0.8.x results (Thai)](PLAN-ROOTBANK-TOWN.md)

[Browse the 28 illustrated basin variants](concept/new-basin-concepts.html). Version 0.8.2 lights the upper floor of the Rootbank trade hall. Version 0.8.1 gives every Rootbank town one special building (a boat merchant's manor or the archive under the roots), a fixed budget of four reward containers, a boat guild banner and three lore books in English and Thai. Version 0.8.0 rebuilds Rootbank as a river town on a fixed jigsaw layout: a bell plaza and four streets with a trade hall, market, warehouse, garden and 16 or more dwellings, on a smaller pad; about 44% of basins get one (measured offline with real biomes), and zombie villages are gone. Use a fresh world. Version 0.7.3 opens the creek in front of every village dock into a 16-block-wide river port with room to turn a boat. Version 0.7.2 makes Rootbank a river-port village: a basin gets one only where a dock can be walked to. Version 0.7.1 widens sea waterfalls to 40–96 blocks where open sea reaches that much rim, parted by rocks, with plunge pools along the curtain. Version 0.7.0 moves a stronghold lying under dug basin ground straight down so it stays covered; eyes of ender point to the same spot. Version 0.6.3 checks village links and dock paths for steps higher than one block (plank bridges stay at floor height where the ground dips, gorges included), leaves the pad, paths and dock out of worlds with Generate Structures off, and measures the pad's distance from the roots to its true corner. Version 0.6.2 links the village to the nearest walkway with a dirt path (plank bridges over creeks) and builds a small dock on wide water nearby when there is any. Version 0.6.1 gives that village its Rootbank look: dark oak frames, mossy stone, Yggdrasil-leaf hedges and Shroomlight root lamps, through pool aliases that leave vanilla villages elsewhere unchanged. Version 0.6.0 adds the Rootbank village: in about one basin in six in the 0.6.3 preview, a levelled pad on the floor holds a vanilla jigsaw village (Plains pieces and vanilla village mechanics; villagers, golems, raids and `/locate structure` still need an in-game check); basins without a village are identical to 0.5.1. Version 0.5.1 adds flower patches that follow the wet (ferns, moss and orchids by water, meadow flowers on drier floor) and, in about a third of basins, mossy boulders beside the roots, partly overgrown by them. Version 0.5.0 runs glowing Shroomlight veins from the trunk down every root, fading toward the tips and only where the bark shows, and in about 45% of basins drops a broken Yggdrasil limb across a narrow creek near a walkway. Basin layouts are the same as 0.4.1. Version 0.4.1 keeps open-meadow trees a full 28 blocks off the walkways. Version 0.4.0 raises a walkable ridge to Y 80–90 round the rim on dry land (none where the rim meets sea, beach, river or swamp), opens a sea waterfall in about one in four coast basins, adds fallen logs and an old Yggdrasil limb, and puts the fan tops in low passes. Villages may start on the ridge slope; nothing starts on its crest. Version 0.3.3 keeps one of every four former basin sites, chosen per seed. Existing chunks keep their terrain. Version 0.3.2 adds three crown shapes, daylight-transmitting Yggdrasil leaves and sparse meadows. Use a fresh world for whole trees and uninterrupted terrain. Version 0.3.1 introduced new layouts. The three outline types change layouts at some coordinates used by 0.3.0, so newly generated chunks can meet older terrain abruptly.

**0.6.3 verification.** An independent terrain check counted the deck at all 59 dock approaches sampled across three seeds with simulated biomes. No centre-line step exceeded one block. The preview now samples deck height on entry to the dock. The structures-off check reuses a confirmed village and passes for seed `103`. See the [home playtest checklist](HOME-TEST-HANDOFF.md).

## Build

```powershell
.\build.ps1            # needs D:/minecraft/Install with NeoForge 21.1.268 and a JDK 21+ (JAVA_HOME)
```

Output: `build/yggdrasil-basin-0.8.2.jar`

A ready-to-install copy of the current version is kept in [release/](release/).

`/yggdrasil locate` requires permission level 2 (OP on a server, or cheats enabled in singleplayer).

## Offline review

Run with PowerShell 7 and JDK 21. This compiles the mod and checks templates, loot codecs, real-biome village assembly, structures-off behaviour and strongholds without launching Minecraft:

```powershell
.\tools\village\check-offline.ps1 -JdkBin 'path/to/jdk-21/bin'
python tools/village/test_templates.py
```

Logs are written to `build/offline-review/`. The Python checks cover every staircase step and its headroom, and compare all 13 generated templates with the checked-in NBT. Gameplay testing is deferred to the user; offline checks do not establish villager AI, fluid updates, raids or FPS.

## In-game check (user-run later)

```powershell
.\build.ps1 -WithProbe
# Keep only one version of Yggdrasil Basin in build/qa/game/mods.
.\build\qa\launch.ps1
```

Look for `BASIN_QA` lines in `build/qa/game/client-test.log`. The old 0.1.0 run is kept as `build/qa/client-test-0.1.0.log`.

## Layout preview without the game

`tools/preview/forest/yggdrasil/Preview.java` renders top-down maps and checks water containment:

```bash
javac --release 21 -d out src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths,VillageSite}.java tools/preview/forest/yggdrasil/Preview.java
java -cp out forest.yggdrasil.Preview 12345 render sheet     # four example variants on land and sea
java -cp out forest.yggdrasil.Preview 12345 render 8 ocean   # eight basins over open sea
```
