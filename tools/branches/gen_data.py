"""Write the data files of the fallen branches: structures, structure set, biome and block tags, keeper chest loot.

    python tools/branches/gen_data.py <repo root>

Running it again gives the same files.
"""
import json
import sys
from pathlib import Path

VANILLA = ["#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_jungle", "#minecraft:is_savanna",
           "#minecraft:is_badlands", "#minecraft:is_beach", "minecraft:plains", "minecraft:sunflower_plains",
           "minecraft:meadow", "minecraft:snowy_plains", "minecraft:desert", "minecraft:swamp",
           "minecraft:mangrove_swamp"]


def common(*names):
    """Loader convention tags: a pack without them must still load."""
    return [{"id": "#c:" + n, "required": False} for n in names]


BIOME_TAGS = {
    "has_structure/fallen_branch": VANILLA + common(
        "is_forest", "is_taiga", "is_jungle", "is_savanna", "is_badlands", "is_beach", "is_plains", "is_desert",
        "is_swamp", "is_snowy"),
    "branch_variant/snowy": ["minecraft:snowy_plains", "minecraft:snowy_taiga", "minecraft:snowy_beach",
                             "minecraft:snowy_slopes", "minecraft:ice_spikes", "minecraft:grove",
                             "minecraft:frozen_peaks", "minecraft:jagged_peaks"] + common("is_snowy", "is_icy"),
    "branch_variant/coastal": ["#minecraft:is_beach"] + common("is_beach"),
    "branch_variant/arid": ["#minecraft:is_savanna", "#minecraft:is_badlands", "minecraft:desert"]
    + common("is_desert", "is_badlands", "is_savanna"),
    "branch_variant/lush": ["#minecraft:is_jungle", "minecraft:swamp", "minecraft:mangrove_swamp"]
    + common("is_jungle", "is_swamp"),
    "no_fallen_branch": ["#minecraft:is_ocean", "#minecraft:is_river"]
    + common("is_void", "is_underground", "is_magical"),
}
CANNOT_REPLACE = ["#minecraft:" + t for t in ("features_cannot_replace", "planks", "stairs", "slabs", "walls",
                                              "fences", "doors", "beds", "stone_bricks", "wool")]
# item, weight, min, max
CHEST = [("minecraft:bread", 4, 1, 3), ("minecraft:apple", 3, 1, 3), ("minecraft:emerald", 2, 1, 3),
         ("yggdrasil:yggdrasil_wood", 3, 4, 12), ("yggdrasil:yggdrasil_leaves", 2, 4, 8),
         ("minecraft:candle", 2, 1, 2), ("minecraft:paper", 2, 2, 5), ("minecraft:string", 2, 2, 4)]


def write(root, path, value):
    target = root / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8", newline="\n")


def loot(new_format):
    entries = []
    for name, weight, low, high in CHEST:
        count = {"type": "minecraft:uniform", "min": low, "max": high}
        function = ({"modifier": [{"type": "minecraft:set_count", "count": count}]} if new_format
                    else {"functions": [{"function": "minecraft:set_count", "count": count}]})
        entries.append({"type": "minecraft:item", "name": name, "weight": weight, **function})
    return {"type": "minecraft:chest",
            "pools": [{"rolls": {"type": "minecraft:uniform", "min": 3, "max": 5}, "entries": entries}],
            "random_sequence": "yggdrasil:chests/keeper_branch"}


def main(repo):
    shared = Path(repo) / "src/main/resources/data/yggdrasil"
    new = Path(repo) / "ports/common-26.4/src/main/resources/data/yggdrasil"
    for name, inhabited in (("fallen_branch", False), ("keeper_branch", True)):
        write(shared, f"worldgen/structure/{name}.json", {
            "type": "yggdrasil:fallen_branch", "biomes": "#yggdrasil:has_structure/fallen_branch",
            "step": "surface_structures", "terrain_adaptation": "none", "spawn_overrides": {},
            "inhabited": inhabited})
    write(shared, "worldgen/structure_set/fallen_branches.json", {
        "structures": [{"structure": "yggdrasil:fallen_branch", "weight": 3},
                       {"structure": "yggdrasil:keeper_branch", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 40, "separation": 16, "salt": 1387200131,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 6}}})
    write(shared, "tags/worldgen/structure/fallen_branches.json",
          {"values": ["yggdrasil:fallen_branch", "yggdrasil:keeper_branch"]})
    for name, values in BIOME_TAGS.items():
        write(shared, f"tags/worldgen/biome/{name}.json", {"values": values})
    write(shared, "tags/block/branch_cannot_replace.json", {"values": CANNOT_REPLACE})
    write(shared, "loot_table/chests/keeper_branch.json", loot(False))
    write(new, "loot_table/chests/keeper_branch.json", loot(True))
    print("branch data written")


if __name__ == "__main__":
    main(sys.argv[1])
