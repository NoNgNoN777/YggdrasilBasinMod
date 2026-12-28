# Yggdrasil Basin — Modpack & Server Guide (1.2.0+, with 1.3.0 additions)

Everything a modpack author or server admin needs to integrate **Yggdrasil Basin** using Datapacks, **KubeJS**, **LootJS**, and **FTB Quests**—with zero Java changes required.

---

## 1. Quick Reference: All Mod IDs

### Structures & Structure Tags
| Kind | ID | Notes |
| --- | --- | --- |
| Structure | `yggdrasil:rootbank_village` | Market town (smallest Rootbank tier) |
| Structure | `yggdrasil:rootbank_town` | Craft town (medium Rootbank tier) |
| Structure | `yggdrasil:rootbank_port` | River port (largest Rootbank tier) |
| Structure | `yggdrasil:rootbank2_village`, `rootbank2_town`, `rootbank2_port` | The same three tiers in the 1.3 style (worlds created with 1.3.0+); in `#yggdrasil:rootbank` too |
| Structure | `yggdrasil:fallen_branch` | A fallen world-tree branch (1.3.0+) |
| Structure | `yggdrasil:keeper_branch` | An inhabited fallen branch with a Branch Keeper (1.3.0+) |
| Structure Tag | `#yggdrasil:rootbank` | All three Rootbank settlement tiers (used by `/locate structure #yggdrasil:rootbank`) |
| Structure Tag | `#yggdrasil:fallen_branches` | Both branch structures (`/locate structure #yggdrasil:fallen_branches`) |
| Structure Tag | `#yggdrasil:sink_under_basin` | Structures pushed below carved basin floors. Finite concentric-ring placements (such as vanilla Stronghold) are avoided by tree roots and Canopy Walk / Heartwood / Old Landing siting; non-concentric modded strongholds (such as **YUNG's Better Strongholds**) instead defer to the world tree by dropping starts that overlap the trunk core (`TRUNK_EXCLUDE_BLOCKS`). Default: `["#minecraft:eye_of_ender_located"]`. |
| Structure Tag | `#yggdrasil:allowed_in_basin` | Structures always allowed inside a basin. Default: `["#minecraft:eye_of_ender_located"]`. |
| Structure Tag | `#yggdrasil:blocked_in_basin` | Structures always blocked inside a basin (overrides `allowed_in_basin` and `sink_under_basin`). Default: `[]`. |
| Structure Set | `yggdrasil:fallen_branches` | Spacing 40 / separation 16 chunks, weights 3 (empty) to 1 (inhabited), kept 6 chunks from `#minecraft:villages`. Measured on vanilla terrain, 36% are inhabited: where one kind does not fit, the game tries the other. |

> **World-origin rule:** In worlds created on **1.2.0+**, structures from other namespaces are **blocked inside basins by default** unless listed in `#yggdrasil:allowed_in_basin` or `#yggdrasil:sink_under_basin`. Worlds created on 1.0.x / 1.1.x keep their original behavior so existing saves stay consistent, with one exception: structures in `#yggdrasil:sink_under_basin` (modded strongholds by default) that generate in **new chunks** are lowered under basins in every world, including older ones. Strongholds that already exist do not move.

### Fallen Branches (1.3.0+)
- Where they may lie: `#yggdrasil:has_structure/fallen_branch`. `#yggdrasil:no_fallen_branch` always wins (oceans, rivers, void, underground and magical biomes by default), so you can exclude a biome without rewriting someone else's tag.
- Which look they take: `#yggdrasil:branch_variant/snowy`, `coastal`, `arid`, `lush` (checked in that order); any other biome gets the temperate look.
- Blocks a branch never overwrites: `#yggdrasil:branch_cannot_replace`.
- They are placed only in the Overworld with vanilla-style noise terrain, away from basins, on fairly level dry ground, and only where a player can step into the mouth. `/yggdrasil info` prints how many biomes qualify, per look.
- To turn them off with a datapack, put this in `data/yggdrasil/tags/worldgen/biome/has_structure/fallen_branch.json`:
```json
{ "replace": true, "values": [] }
```
  Branches inside basins (worlds created with 1.3.0+) are part of the basin itself and are not affected by this tag. With Generate Structures off there are none outside basins, and those inside are bare, without keepers.

### Branch Keeper (1.3.0+)
- Entity: `yggdrasil:branch_keeper`.
- Trades: `data/yggdrasil/keeper_trades/common.json` plus one file per look (`temperate`, `snowy`, `arid`, `lush`, `coastal`, `basin`). Each trade has `cost`, optional `cost_b`, `result` and `max_uses`; `"item": "local"` means the look's local goods, which the look's own file names in `local`. Keep that field when you rewrite a file: the Root Key in `common.json` is paid with local goods. A broken line is skipped and logged, and so is every trade in local goods when the look's file names none; a file with nothing usable falls back to the built-in one.

### Biomes & Biome Tags
- Biome: `yggdrasil:basin`
- Structure placement biome tag: `#yggdrasil:has_structure/rootbank_village`
- **Water-edge biome detection (1.2.0+ worlds):** Basins automatically detect coastal/river/swamp edges using:
  - Sea (level 2): `#minecraft:is_ocean`, `#minecraft:is_deep_ocean`
  - Shore / river / swamp (level 1): `#minecraft:is_beach`, `#minecraft:is_river`, `#c:is_swamp`, `#c:is_beach`, `#c:is_river`, `#c:is_ocean`, `#c:is_shallow_ocean`
  - **Do NOT tag jungle or lush cave biomes with `#c:is_swamp`**, and note that Yggdrasil intentionally ignores `#c:is_wet` / `#c:is_wet/overworld` because those include jungles and lush caves.

### Blocks, Items & Block/Item Tags
- Registered item: `yggdrasil:root_key` (registered mod item — reference directly by ID in KubeJS/LootJS)
- Registered blocks: `yggdrasil:yggdrasil_wood`, `yggdrasil:stripped_yggdrasil_wood`, `yggdrasil:yggdrasil_planks`, `yggdrasil:yggdrasil_stairs`, `yggdrasil:yggdrasil_leaves`
- Added in 1.3.0: `yggdrasil:yggdrasil_slab`, `yggdrasil_fence`, `yggdrasil_fence_gate`, `yggdrasil_door`, `yggdrasil_trapdoor`, `yggdrasil_button`, `yggdrasil_pressure_plate` (in the matching `#minecraft:wooden_*` tags)
- Block tags: `#yggdrasil:wood`, `#yggdrasil:slow_burning`
- Item tags: `#yggdrasil:wood` (intentionally **not** in `#minecraft:logs` so tree-felling mods like FallingTree ignore the giant world tree)

### Loot Tables
- **Heartwood:**
  - `yggdrasil:chests/heartwood/key`
  - `yggdrasil:chests/heartwood/common`
  - `yggdrasil:chests/heartwood/secret_dry`
  - `yggdrasil:chests/heartwood/secret_sap`
  - `yggdrasil:chests/heartwood/secret_subroot`
  - `yggdrasil:spawners/heartwood/reward`
  - `yggdrasil:spawners/heartwood/reward_ominous` (1.3.0+)
  - `yggdrasil:vaults/heartwood/root`
- **Rootbank:**
  - `yggdrasil:chests/rootbank/abandoned_landing`
  - `yggdrasil:chests/rootbank/archive`
  - `yggdrasil:chests/rootbank/cargo`
  - `yggdrasil:chests/rootbank/manor`
  - `yggdrasil:chests/rootbank/old_landing`
  - `yggdrasil:chests/rootbank/old_landing_key`
  - `yggdrasil:chests/rootbank/trade_hall`
- **Fallen branches (1.3.0+):**
  - `yggdrasil:chests/keeper_branch`

### Advancements (for FTB Quests)
- `yggdrasil:heartwood/root` — Beneath the Great Canopy (*Discover a Yggdrasil Basin*)
- `yggdrasil:heartwood/enter_heartwood` — Into the Heartwood (*Open a chest inside the Heartwood labyrinth*)
- `yggdrasil:heartwood/root_key` — Key to the Deep (*Obtain a Root Key inside the Heartwood*)
- `yggdrasil:heartwood/open_vault` — Heart of Yggdrasil (*Unlock the Root Vault at the bottom of the Heartwood*)
- `yggdrasil:heartwood/secret_room` — Behind the Roots (*Uncover and loot a hidden Heartwood chamber*)

### Operator Commands (OP level 2)
- `/yggdrasil locate` — Nearest world tree, view teleport, Rootbank town, and creek bridge
- `/yggdrasil info` — Shows mod version, `world_origin`, active feature flags, water rule + detected modded water biomes, active `#yggdrasil:*` structure tags, Stronghold placement types, and cache sizes

---

## 2. Recipes & Examples

### A. Allow a modded structure inside basins (Datapack or KubeJS)
Place at `data/yggdrasil/tags/worldgen/structure/allowed_in_basin.json` (or `kubejs/data/yggdrasil/tags/worldgen/structure/allowed_in_basin.json` in KubeJS):

```json
{
  "replace": false,
  "values": [
    { "id": "dungeons_arise:greenwood_pub", "required": false },
    { "id": "dungeons_arise:fishing_hut", "required": false }
  ]
}
```

> Always set `"required": false` when referencing optional mod IDs so the datapack still loads if that mod is removed.

### B. Customize Heartwood Root Vault loot (Datapack / LootJS)
To replace or extend the Root Vault table via a standard datapack, override `data/yggdrasil/loot_table/vaults/heartwood/root.json` (or `kubejs/data/yggdrasil/loot_table/vaults/heartwood/root.json`). If using **LootJS** (e.g. LootJS 3.x), target the loot table ID `yggdrasil:vaults/heartwood/root` using your installed LootJS version's API.

### C. Teach Yggdrasil about an untagged modded water biome
Place at `kubejs/data/c/tags/worldgen/biome/is_swamp.json`:
```json
{
  "replace": false,
  "values": [
    { "id": "yourmod:custom_marsh", "required": false }
  ]
}
```

### D. Hook into FTB Quests
Create an **Advancement** task pointing to `yggdrasil:heartwood/open_vault` (or `yggdrasil:heartwood/enter_heartwood`).

---

## 3. Important Warnings for Pack Authors
- **Removing the mod from a 1.1.0+ world deletes the giant tree trunks**, because they are built from `yggdrasil:yggdrasil_wood`.
- **Start a new world** after updating to 1.2.0 to activate the 1.2 biome-tag and modded-structure filtering rules. Existing 1.0/1.1 worlds automatically retain their original generation rules, except for the `#yggdrasil:sink_under_basin` lowering described in section 1.
