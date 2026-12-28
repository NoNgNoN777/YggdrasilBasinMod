"""Generate the data and asset files of the Yggdrasil wood set from the game's dark oak files.

    python tools/woodset/gen_woodset.py <1.21.1 client jar> <26.4 client jar> <repo root>

Only JSON is read from the jars. Textures stay the game's dark oak textures, like the planks and stairs already do.
Running it again gives the same files.
"""
import json
import re
import sys
import zipfile
from pathlib import Path

KINDS = ["slab", "fence", "fence_gate", "door", "trapdoor", "button", "pressure_plate"]
# Vanilla file names that belong to the seven blocks (block models have state suffixes).
NAME = re.compile(r"dark_oak_(slab(_top)?|fence(_inventory|_post|_side)?|fence_gate(_open|_wall|_wall_open)?"
                  r"|door(_(top|bottom)_(left|right)(_open)?)?|trapdoor(_bottom|_open|_top)?"
                  r"|button(_inventory|_pressed)?|pressure_plate(_down)?)\.json")
BLOCK_TAGS = {"slab": "wooden_slabs", "fence": "wooden_fences", "fence_gate": "fence_gates", "door": "wooden_doors",
              "trapdoor": "wooden_trapdoors", "button": "wooden_buttons", "pressure_plate": "wooden_pressure_plates"}
# Vanilla lets fire catch slabs, fences and gates, but not doors, trapdoors, buttons or plates.
BURNS = ["slab", "fence", "fence_gate"]
# NeoForge 1.21.1 fuel: twice vanilla, like the four older Yggdrasil wood blocks.
FUEL = {"slab": 300, "fence": 600, "fence_gate": 600, "door": 400, "trapdoor": 600, "button": 200,
        "pressure_plate": 600}
LANG = {"en_us": {"slab": "Yggdrasil Slab", "fence": "Yggdrasil Fence", "fence_gate": "Yggdrasil Fence Gate",
                  "door": "Yggdrasil Door", "trapdoor": "Yggdrasil Trapdoor", "button": "Yggdrasil Button",
                  "pressure_plate": "Yggdrasil Pressure Plate"},
        "th_th": {"slab": "แผ่นไม้อิกดราซิลครึ่งบล็อก", "fence": "รั้วไม้อิกดราซิล",
                  "fence_gate": "ประตูรั้วไม้อิกดราซิล", "door": "ประตูไม้อิกดราซิล",
                  "trapdoor": "ประตูกลไม้อิกดราซิล", "button": "ปุ่มไม้อิกดราซิล",
                  "pressure_plate": "แผ่นเหยียบไม้อิกดราซิล"}}


def rename(value, in_textures=False):
    """Point every id and model reference at our blocks; texture references keep the vanilla textures."""
    if isinstance(value, dict):
        return {k: rename(v, in_textures or k == "textures") for k, v in value.items()}
    if isinstance(value, list):
        return [rename(v, in_textures) for v in value]
    if isinstance(value, str) and not in_textures:
        return re.sub(r"^minecraft:((?:block/|item/|blocks/)?)dark_oak_", r"yggdrasil:\1yggdrasil_", value)
    return value


def vanilla(jar, patterns):
    with zipfile.ZipFile(jar) as z:
        for entry in z.namelist():
            for prefix, to in patterns:
                if entry.startswith(prefix):
                    rest = entry[len(prefix):]
                    if NAME.fullmatch(rest.rsplit("/", 1)[-1]):
                        yield to + rest.replace("dark_oak_", "yggdrasil_"), rename(json.loads(z.read(entry)))


ASSETS = [("assets/minecraft/blockstates/", "assets/yggdrasil/blockstates/"),
          ("assets/minecraft/models/block/", "assets/yggdrasil/models/block/"),
          ("assets/minecraft/models/item/", "assets/yggdrasil/models/item/")]
DATA = [("data/minecraft/recipe/", "data/yggdrasil/recipe/"),
        ("data/minecraft/loot_table/blocks/", "data/yggdrasil/loot_table/blocks/"),
        ("data/minecraft/advancement/recipes/", "data/yggdrasil/advancement/recipes/")]


def write(root, path, value):
    target = root / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def add_to_tag(root, path, ids):
    target = root / path
    tag = json.loads(target.read_text(encoding="utf-8")) if target.exists() else {"replace": False, "values": []}
    tag["values"] += [i for i in ids if i not in tag["values"]]
    write(root, path, tag)


def block(kind):
    return "yggdrasil:yggdrasil_" + kind


def main(old_jar, new_jar, repo):
    shared = Path(repo) / "src/main/resources"
    new = Path(repo) / "ports/common-26.4/src/main/resources"
    old_files = dict(vanilla(old_jar, ASSETS + DATA))
    for path, value in old_files.items():
        write(shared, path, value)
    # 26.4 shares a file unless its own version of the game writes it differently.
    for path, value in vanilla(new_jar, ASSETS + DATA + [("assets/minecraft/items/", "assets/yggdrasil/items/")]):
        if path.startswith("data/") or path.startswith("assets/yggdrasil/items/") or old_files.get(path) != value:
            write(new, path, value)
    for kind in KINDS:
        for folder in ("block", "item"):
            add_to_tag(shared, f"data/minecraft/tags/{folder}/{BLOCK_TAGS[kind]}.json", [block(kind)])
    add_to_tag(shared, "data/minecraft/tags/block/mineable/axe.json", [block(k) for k in KINDS])
    add_to_tag(shared, "data/yggdrasil/tags/block/slow_burning.json", [block(k) for k in BURNS])
    for lang, names in LANG.items():
        path = f"assets/yggdrasil/lang/{lang}.json"
        text = json.loads((shared / path).read_text(encoding="utf-8"))
        for kind, label in names.items():
            text["block.yggdrasil.yggdrasil_" + kind] = label
        write(shared, path, text)
    fuels = Path(repo) / "src/neoforge/resources/data/neoforge/data_maps/item/furnace_fuels.json"
    fuel_map = json.loads(fuels.read_text(encoding="utf-8"))
    for kind, ticks in FUEL.items():
        fuel_map["values"][block(kind)] = {"burn_time": ticks}
    fuels.write_text(json.dumps(fuel_map, indent=2) + "\n", encoding="utf-8", newline="\n")
    print(f"wood set: {len(old_files)} shared files")


if __name__ == "__main__":
    main(*sys.argv[1:4])
