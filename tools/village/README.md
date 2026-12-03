# Village planning tools

Prototypes behind [VILLAGE-PLAN.md](../../VILLAGE-PLAN.md). Nothing here ships in the mod.

- `nbt.py`, `render_nbt.py`: read vanilla structure `.nbt` files and draw them isometric, as vanilla or with the planned Rootbank block swaps (`rb:` prefix). `custom:rootlamp` and `custom:dock` draw the two new pieces.
  Extract `data/minecraft/structure/village/plains/` from the 1.21.1 client jar first, then:
  `python render_nbt.py <plains dir> out.png 22 houses/plains_small_house_1 rb:houses/plains_small_house_1`
- `gen_data.py`: writes the mod's village data (template pools, processor lists, structure, root-lamp `.nbt`) from the vanilla client jar: `python gen_data.py <1.21.1.jar> <repo root>`.
- `SiteMap.java`: top-down map of one village basin from the mod's real `VillageSite`. `java forest.yggdrasil.SiteMap <seed> LAKE:dock out.png 560`. Compile with the pure classes (`Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths,VillageSite`) and the Preview tool.
- `VillageDataCheck.java`: loads vanilla and mod data through the game's codecs and runs the real jigsaw assembly on village basins, without launching the game. Needs the NeoForge 21.1.268 server libraries (patched server jar, server srg and extra jars, libraries without the old guava/gson/asm duplicates) and every mod class except `LeafColors`. `java forest.yggdrasil.VillageDataCheck <seed> <villages> <repo root>` ends with `CHECK OK`. In 0.6.3 the structures-off check looks for a fresh village along a single row of 12 basin cells. Seed `103` never rolls a village in that row, so this assertion fails even when disabling structures works. Reuse a village found during the assembly loop when updating the checker.
