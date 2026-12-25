"""Offline regression checks; does not start Minecraft or change generated data."""
import json
import pathlib
import unittest

import nbt
import reborn
import templates

DATA = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/data/yggdrasil"
# Both town styles: (templates, folder, stairs block, floor block).
STYLES = ((templates.OWN, "rootbank", "minecraft:dark_oak_stairs", "minecraft:dark_oak_planks"),
          (reborn.OWN, "rootbank2", "yggdrasil:yggdrasil_stairs", "yggdrasil:yggdrasil_planks"))
FULL_BLOCKS = ("_planks", "_log", "_wood", "cobblestone", "bookshelf", "barrel", "calcite", "terracotta", "copper",
               "stone_bricks")
# Beds and villager spawns of the vanilla buildings the old town borrows.
VANILLA = {"plains_big_house_1": (4, 4), "plains_small_farm_1": (0, 0), "plains_cartographer_1": (0, 0),
           "plains_temple_3": (0, 0), "plains_masons_house_1": (0, 0)}


def flood_light(building):
    """Block light from the lamps and lanterns: full blocks stop it."""
    light = {p: 15 for p, c in building.cells.items() if c[0] in ("minecraft:shroomlight", "minecraft:lantern")}
    todo = list(light)
    for x, y, z in todo:                       # grows while it is walked: a breadth-first flood
        for q in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
            block = building.get(*q)
            if block is not None and not block.endswith(FULL_BLOCKS) and light.get(q, 0) < light[x, y, z] - 1:
                light[q] = light[x, y, z] - 1
                todo.append(q)
    return light


def passable(building, p):
    cell = building.cells.get(p)
    if cell is None:
        return True
    name = cell[0]
    return (name == "minecraft:air" or name.endswith(("_door", "_carpet"))
            or name == "minecraft:jigsaw" and cell[2]["final_state"] == "minecraft:air")


def solid(building, p):
    return p[1] <= 0 if p not in building.cells else not passable(building, p)


def walkable(building):
    """Every standing place reachable from the entrance, one block up or down at a time."""
    start = [p for p, c in building.cells.items()
             if c[0] == "minecraft:jigsaw" and c[2]["name"] == "minecraft:building_entrance"][0]
    seen, todo = {start}, [start]
    sx, sy, sz = building.size
    for x, y, z in todo:
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                q = (x + dx, y + dy, z + dz)
                if q in seen or not (0 <= q[0] < sx and 0 <= q[1] < sy - 1 and 0 <= q[2] < sz):
                    continue
                if passable(building, q) and passable(building, (q[0], q[1] + 1, q[2])) \
                        and solid(building, (q[0], q[1] - 1, q[2])):
                    seen.add(q)
                    todo.append(q)
    return seen


def census(folder, name):
    """(beds, villager spawns) of a packaged template."""
    tree = nbt.load(DATA / "structure" / folder / (name + ".nbt"))
    beds = villagers = 0
    for block in tree["blocks"]:
        state = tree["palette"][block["state"]]
        if state["Name"].endswith("_bed") and state["Properties"]["part"] == "foot":
            beds += 1
        if "villagers" in block.get("nbt", {}).get("pool", ""):
            villagers += 1
    return beds, villagers


def pool_mean(folder, pool):
    """Weighted mean (beds, villager spawns) of one jigsaw pool."""
    elements = json.loads((DATA / "worldgen/template_pool" / folder / (pool + ".json")).read_text("utf-8"))["elements"]
    total = beds = villagers = 0
    for entry in elements:
        namespace, path = entry["element"]["location"].split(":")
        name = path.rsplit("/", 1)[-1]
        if namespace == "minecraft":
            counted = VANILLA.get(name, (1, 1))          # the other plains small houses: one bed, one villager
        else:
            counted = census(folder, name)
        total += entry["weight"]
        beds += counted[0] * entry["weight"]
        villagers += counted[1] * entry["weight"]
    return beds / total, villagers / total


class TemplateChecks(unittest.TestCase):
    def test_complete_stairs_and_headroom(self):
        for (own, folder, stairs, floor), (name, start) in (
                (style, pair) for style in STYLES for pair in (("trade_hall", 5), ("manor", 6), ("archive", 4))):
            with self.subTest(town=folder, building=name):
                building = own[name]()
                for step in range(5):
                    x, y, z = start + step, 1 + step, 11
                    block, props, _ = building.cells[x, y, z]
                    self.assertEqual(block, stairs, (name, step))
                    self.assertEqual(props["facing"], "east")
                    self.assertEqual(props["half"], "bottom")
                    for above in (1, 2):
                        self.assertEqual(building.get(x, y + above, z), "minecraft:air",
                                         (name, step, "headroom", above))
                self.assertEqual(building.get(start + 5, 5, 11), floor)

    def test_upper_rooms_are_lit(self):
        """Monsters spawn at block light 0: no standing place on an upper floor may be that dark."""
        for (own, folder, _, _), name in ((style, n) for style in STYLES for n in ("trade_hall", "manor", "archive")):
            with self.subTest(town=folder, building=name):
                building = own[name]()
                light = flood_light(building)
                dark = [(x, 6, z) for (x, y, z), c in building.cells.items()
                        if y == 5 and c[0].endswith(("_planks", "_log", "_wood"))
                        and building.get(x, 6, z) == building.get(x, 7, z) == "minecraft:air"
                        and not light.get((x, 6, z))]
                self.assertEqual(dark, [])

    def test_new_homes_are_lit_and_walkable(self):
        """Each bed and villager spawn connects to the front door, and no roofed floor is dark enough for monsters."""
        for name, factory in reborn.OWN.items():
            if not name.startswith("home_"):
                continue
            with self.subTest(home=name):
                building = factory()
                building.connect()
                reached = walkable(building)
                beds = [p for p, c in building.cells.items() if c[0].endswith("_bed") and c[1]["part"] == "foot"]
                spawns = [p for p, c in building.cells.items()
                          if c[0] == "minecraft:jigsaw" and "villagers" in c[2]["pool"]]
                self.assertGreaterEqual(len(beds), len(spawns))
                self.assertGreater(len(spawns), 0)
                for x, y, z in beds:
                    self.assertTrue(any(abs(x - a) + abs(z - c) == 1 and abs(y - b) <= 1 for a, b, c in reached),
                                    ("bed out of reach", x, y, z))
                for x, y, z in spawns:
                    self.assertIn((x, y + 1, z), reached, "villager spawn cut off")
                light = flood_light(building)
                for (x, y, z), c in building.cells.items():
                    under = building.get(x, y - 1, z) or ""
                    if c[0] != "minecraft:air" or building.get(x, y + 1, z) != "minecraft:air" \
                            or not solid(building, (x, y - 1, z)) or under.endswith(("_bed", "_slab", "_stairs", "_fence")):
                        continue
                    if any(building.get(x, above, z) not in (None, "minecraft:air") for above in range(y + 2, building.size[1])):
                        self.assertTrue(light.get((x, y, z)), ("dark floor", x, y, z))

    def test_new_town_keeps_its_population(self):
        """Beds and villagers of a town in the new style stay within 15% of the old one's."""
        civic = ("trade_hall", "market", "warehouse", "special")
        for dwellings, shops, label in ((16, 0, "market"), (20, 4, "craft"), (24, 4, "port")):
            totals = []
            for folder in ("rootbank", "rootbank2"):
                parts = [(pool_mean(folder, "dwellings"), dwellings), (pool_mean(folder, "mixed"), 4)]
                parts += [(pool_mean(folder, c), 1) for c in civic]
                parts += [(pool_mean(folder, "workshop_" + t), shops / 3) for t in templates.TRADES]
                totals.append([sum(mean[i] * count for mean, count in parts) for i in (0, 1)])
            for i, what in enumerate(("beds", "villagers")):
                with self.subTest(town=label, count=what):
                    self.assertAlmostEqual(totals[1][i] / totals[0][i], 1, delta=.15)

    def test_new_town_uses_its_own_wood(self):
        for name in reborn.OWN:
            with self.subTest(building=name):
                blocks = {state["Name"] for state in nbt.load(DATA / "structure/rootbank2" / (name + ".nbt"))["palette"]} \
                    if (DATA / "structure/rootbank2" / (name + ".nbt")).exists() else set()
                self.assertEqual({b for b in blocks if "dark_oak" in b}, set())

    def test_packaged_templates_match_generator(self):
        for own, folder, _, _ in STYLES:
            packaged = {p.stem for p in (DATA / "structure" / folder).glob("*.nbt")}
            self.assertGreater(len(packaged), 0, folder)
            for name in sorted(packaged):
                with self.subTest(town=folder, building=name):
                    self.assertEqual(nbt.load(DATA / "structure" / folder / (name + ".nbt")), own[name]().tree())
        # Every template of the old town is packaged. The new one leaves the old cottages out.
        self.assertEqual(set(templates.OWN) - {p.stem for p in (DATA / "structure/rootbank").glob("*.nbt")}, set())


if __name__ == "__main__":
    unittest.main()
