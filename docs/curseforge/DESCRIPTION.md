# Yggdrasil Basin

**Discover a forgotten world beneath the roots of a colossal world tree.**

Yggdrasil Basin brings an extraordinary exploration destination to the Overworld. Descend into enormous sunken basins surrounded by towering cliffs, where ancient trees reach toward the world's height limit and glowing roots stretch across the landscape.

Follow winding rivers, discover thriving settlements, uncover abandoned docks, and climb the world tree to witness the basin from above.

## Rootbank Expeditions & Highlights

- **Explorer Maps** — Trade with cartographers for a chance to obtain a map leading to a Yggdrasil tree.
- **Expanded Rootbank Settlements** — Discover three settlement sizes, from peaceful market towns to bustling river ports.
- **River Expeditions** — Follow journals, flags, and lanterns along waterways to discover old landings hidden beneath massive roots.
- **Abandoned Landings** — Explore forgotten warehouses reclaimed by nature, containing supplies, treasure, and stories from the past.
- **Canopy Walk** — Climb lantern-lit wooden stairways winding around the world tree to reach elevated observation platforms.
- **Improved Waterways** — Navigate wider turning bays and raised crossings designed for boat travel.

## Explore the Basin

- **Colossal World Trees** — Three distinct canopy shapes, enormous branches, sprawling roots, and glowing veins.
- **28 Basin Variants** — Discover different terrain formations, cliff styles, meadows, and waterways.
- **Giant Coastal Waterfalls** — Where suitable basins meet the ocean, magnificent waterfalls stretching up to 96 blocks wide descend into the depths.
- **Natural Exploration Routes** — Follow trails through forests, across waterways, and beneath enormous root arches.
- **Adapted Strongholds** — Strongholds beneath affected basin terrain are moved deeper underground to help preserve access to the End.

## Heartwood Labyrinth & Yggdrasil Wood (1.1.0+)

- **Heartwood Dungeon:** Each world tree (when clear of strongholds) hides a 10-floor labyrinth carved inside the giant trunk—descending from the Canopy Walk lookout or a core bubble lift down to the Vault Hall beneath the roots. Explore ring corridors, 8 Trial Spawner fight rooms, 3 hidden rooms behind mangrove-root curtains with moss clues, verdant froglight stair markers, and a Root Hall journal lectern.
- **Hidden Bark Door:** A flush 1×2 sticky-piston bark door is concealed at the base of every trunk (with an inside stone button on all trees, and a camouflaged outside dark-oak button with subtle moss clues on trees without a Canopy Walk).
- **Root Key & Vault:** Find Root Keys in Heartwood key chests, Trial Spawner rewards, or Old Landings to unlock the central Vault (per-player loot).
- **Yggdrasil Wood Set:** Giant trunks are built from new Yggdrasil Wood, Stripped Wood, Planks, and Stairs—harder than dark oak, slow to burn with minimal fire spread, 2× furnace burn time, and excluded from `#minecraft:logs` so tree-felling mods leave the world tree intact. Yggdrasil Leaves also barely spread fire, and salmon now swim in basin waters.

## Fallen Branches, Branch Keeper & Reborn Rootbank (1.3.0+)

- **Fallen World-Tree Branches:** Discover hollow fallen branches across ordinary Overworld biomes (five regional looks: temperate, snowy, arid, lush, and coastal) that point back toward the nearest world tree—plus basin-floor branches in new 1.3.0+ worlds.
- **Branch Keeper NPC:** Meet the Branch Keeper living inside inhabited branches to trade for Yggdrasil wood, leaves, regional goods, a map to the world tree, and one Root Key per player (data-driven trades).
- **Full Yggdrasil Wood Set & Basin Ambience:** Build with 7 new slow-burning Yggdrasil blocks (slab, fence, fence gate, door, trapdoor, button, and pressure plate) and experience drifting spore particles and lush-cave ambience beneath the canopy.
- **Harder Ominous Heartwood Trials:** Ominous Trials inside newly generated Heartwood fight rooms now offer a tougher challenge with a dedicated ominous reward table.
- **Reborn Rootbank Towns:** New 1.3.0+ worlds feature redesigned Rootbank towns with Yggdrasil wood, pale walls, colored roofs, eight new house types, specialized lots, and a central plaza well (older saves retain the classic town style).

## Modpack & Server Ready (1.2.0+)

- **Broad Modpack Compatibility** — Zero `@Redirect` / `@Overwrite` mixins and lowered NeoForge 1.21.1 minimum (21.1.249+), verified in large modpacks (such as Craftoria with 500+ mods).
- **Structure & Stronghold Tags** — Supports modded strongholds (including YUNG's Better Strongholds) via `#yggdrasil:sink_under_basin`, plus `#yggdrasil:allowed_in_basin` and `#yggdrasil:blocked_in_basin` to control modded structures inside basins.
- **Modded Water-Edge Biomes** — Automatically detects modded ocean, beach, river, and swamp biomes via standard Minecraft and `#c:` biome tags.
- **Server & Pre-Gen Ready** — Thread-safe BasinLayout caching for multi-threaded chunk pre-generators (C2ME / Chunky). See [docs/MODPACK-GUIDE.md](https://github.com/NoNgNoN777/YggdrasilBasinMod/blob/main/docs/MODPACK-GUIDE.md) on GitHub for full KubeJS, LootJS, and Datapack integration.

## Life in Rootbank

The people of Rootbank have built their settlements around the rivers that connect the vast basin.

Discover three types of settlements:

- **Market Towns** — Cozy homes, trading halls, farms, and lively marketplaces.
- **Craft Towns** — Specialized workshops featuring sawmills, blacksmiths, or weaving houses.
- **River Ports** — Larger settlements featuring ship repair facilities, fishing nets, cargo yards, and signal towers.

Explore merchant mansions and archives, collect guild banners, discover valuable supplies, and uncover the history of Rootbank through lore books.

Not every basin contains a settlement. Some hold abandoned structures, while others remain untouched wilderness.

## Find Your Way

Begin your journey naturally by trading with cartographers, or explore using commands with cheats enabled.

- `/yggdrasil locate` — Locate the nearest Yggdrasil Basin.
- `/locate structure #yggdrasil:rootbank` — Locate a Rootbank settlement.
- `/yggdrasil info` — Inspect world origin version, active features, modded water biomes, structure tags, and cache stats.

## Requirements

Choose one supported Minecraft version and mod loader:

- **Minecraft Java Edition 1.21.1 (Java 21)** — NeoForge 21.1.249+ (in the 21.1.x series, no additional library mods required) OR Fabric Loader 0.20.1+ with Fabric API 0.116.0+ for Minecraft 1.21.1.
- **Minecraft Java Edition 26.4 (Java 25)** — Fabric Loader 0.20.1+ with Fabric API 0.169.0+ for Minecraft 26.4 OR NeoForge 26.4.0.16-beta+ (no additional library mods required).
- Download only the single Yggdrasil Basin file matching your Minecraft version and mod loader.
- For multiplayer, install the matching mod version and required dependencies on both the client and server.

## World Generation

**A new world is highly recommended.**

Enable Generate Structures to experience all available exploration features.

Existing worlds retain their original generation rules. Previously generated terrain will not automatically update.

Always back up your worlds before updating.

**Removing the mod deletes the world tree trunks** in worlds created with 1.1.0 or later, because they are built from the mod's own Yggdrasil Wood.

## Feedback and Bug Reports

Found a generation issue, unexpected terrain, or a problem with a settlement?

Please include your mod version, world seed, coordinates, screenshots, and mod list when reporting issues. If you attach `latest.log`, remove personal information first.

[Report an Issue](https://github.com/NoNgNoN777/YggdrasilBasinMod/issues)

All Rights Reserved. This is an independent mod, not an official Minecraft product.
