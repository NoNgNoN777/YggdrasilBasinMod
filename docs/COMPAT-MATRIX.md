# Yggdrasil Basin — Modpack Compatibility Matrix

Status of compatibility checks against real modpacks (using [tools/modpack-scan](../tools/modpack-scan/README.md) and in-game testing).

| Modpack | Loader & MC | Key Mods Checked | Offline JAR Scan (1.2.0) | In-Game Playtest | Date / Tester |
| --- | --- | --- | --- | --- | --- |
| **Craftoria** | NeoForge `21.1.249` · MC `1.21.1` (523 mods) | YUNG's Better Strongholds 5.1.3, Tectonic 3.0.28, TerraBlender 4.1.0.8, Oh The Biomes We've Gone, Lithostitched 1.8.0-beta6, C2ME 0.4.0-alpha.0.120, ModernFix 5.27.24, Dungeons Arise 2.1.68, Structory 1.3.7, KubeJS, LootJS, FTB Quests, Xaero's | **Pass** — NeoForge range lowered to `[21.1.249,21.2)`; 0 mixin conflicts; 8 modded water biomes detected via tags; YUNG's Stronghold covered by `#yggdrasil:sink_under_basin` | Pending owner playtest | 2026-12-15 (offline scan) |
| **Tensura Neo Otherworld** | NeoForge `21.1.265` · MC `1.21.1` (265 mods) | **StructBlend 1.0.3**, YUNG's Better Strongholds 5.1.3, Regions Unexplored 0.6.2, TerraBlender, CTOV 3.5.9a, Yeehaw Towns, Dungeons Arise, Lithium 0.15.3, Lithostitched 1.8.0, ModernFix 5.27.27, KubeJS, LootJS, Xaero's | **Pass** — `StructureMixin` switched from `@Redirect` to `@Inject` on `Structure.generate` (resolves StructBlend conflict); 7 modded water biomes detected via tags; YUNG's Stronghold covered | Pending owner playtest | 2026-12-15 (offline scan) |
| **Fantasy MC Fabric** | Fabric Loader `0.20.1` · Fabric API `0.116.17` · MC `1.21.1` (135 mods) | YUNG's Better Strongholds 5.1.3 (Fabric), Nature's Spirit 2.2.6, Clifftree 3.1.4b, Terrestria, Dungeons and Taverns 4.4.4, nova_structures, C2ME 0.4.0-alpha.0.30, Lithium 0.15.4, Lithostitched 1.8.1, ModernFix 5.25.1 | **Pass** — 0 mixin conflicts; 8 modded water biomes detected via tags; `nova_structures:end_castle` safely ignored (Overworld-only check) | Pending owner playtest | 2026-12-15 (offline scan) |

> See [PLAN-1.2-MODPACK-READY.md](PLAN-1.2-MODPACK-READY.md#8-ลองในเกม-เจ้าของทำ-หลังโค้ดเสร็จ) for the in-game verification checklist per modpack.
