# Village planning tools

Prototypes behind [VILLAGE-PLAN.md](../../VILLAGE-PLAN.md). Nothing here ships in the mod.

- `nbt.py`, `render_nbt.py`: read vanilla structure `.nbt` files and draw them isometric, as vanilla or with the planned Rootbank block swaps (`rb:` prefix). `custom:rootlamp` and `custom:dock` draw the two new pieces.
  Extract `data/minecraft/structure/village/plains/` from the 1.21.1 client jar first, then:
  `python render_nbt.py <plains dir> out.png 22 houses/plains_small_house_1 rb:houses/plains_small_house_1`
- `SiteProbe.java`: the village site search on the real basin layouts (fake biomes from Preview). `java forest.yggdrasil.SiteProbe <seed> <span>` prints how many basins get a village after the 25% roll, with search times.
- `SiteMap.java`: top-down map of one basin with its site. `java forest.yggdrasil.SiteMap <seed> LAKE:dock out.png 560`

Compile both against the mod's pure classes, as for the Preview tool:
`javac --release 21 -d out src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain,RootLightPaths}.java tools/preview/forest/yggdrasil/Preview.java tools/village/forest/yggdrasil/*.java`