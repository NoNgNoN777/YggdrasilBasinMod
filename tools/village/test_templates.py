"""Offline regression checks; does not start Minecraft or change generated data."""
import pathlib
import unittest

import nbt
import templates


class TemplateChecks(unittest.TestCase):
    def test_complete_stairs_and_headroom(self):
        for name, start in (("trade_hall", 5), ("manor", 6), ("archive", 4)):
            with self.subTest(building=name):
                building = templates.OWN[name]()
                for step in range(5):
                    x, y, z = start + step, 1 + step, 11
                    block, props, _ = building.cells[x, y, z]
                    self.assertEqual(block, "minecraft:dark_oak_stairs", (name, step))
                    self.assertEqual(props["facing"], "east")
                    self.assertEqual(props["half"], "bottom")
                    for above in (1, 2):
                        self.assertEqual(building.get(x, y + above, z), "minecraft:air",
                                         (name, step, "headroom", above))
                self.assertEqual(building.get(start + 5, 5, 11), "minecraft:dark_oak_planks")

    def test_upper_rooms_are_lit(self):
        """Monsters spawn at block light 0: no standing place on an upper floor may be that dark."""
        for name in ("trade_hall", "manor", "archive"):
            with self.subTest(building=name):
                building = templates.OWN[name]()
                light = {p: 15 for p, c in building.cells.items()
                         if c[0] in ("minecraft:shroomlight", "minecraft:lantern")}
                todo = list(light)
                for x, y, z in todo:                       # grows while it is walked: a breadth-first flood
                    for q in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
                        block = building.get(*q)
                        solid = block is not None and block.endswith(("_planks", "_log", "cobblestone", "bookshelf", "barrel"))
                        if block is not None and not solid and light.get(q, 0) < light[x, y, z] - 1:
                            light[q] = light[x, y, z] - 1
                            todo.append(q)
                dark = [(x, 6, z) for (x, y, z), c in building.cells.items()
                        if y == 5 and c[0].endswith(("_planks", "_log"))
                        and building.get(x, 6, z) == building.get(x, 7, z) == "minecraft:air"
                        and not light.get((x, 6, z))]
                self.assertEqual(dark, [])

    def test_packaged_templates_match_generator(self):
        root = pathlib.Path(__file__).resolve().parents[2]
        folder = root / "src/main/resources/data/yggdrasil/structure/rootbank"
        for name, factory in templates.OWN.items():
            with self.subTest(building=name):
                self.assertEqual(nbt.load(folder / (name + ".nbt")), factory().tree())


if __name__ == "__main__":
    unittest.main()
