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

    def test_packaged_templates_match_generator(self):
        root = pathlib.Path(__file__).resolve().parents[2]
        folder = root / "src/main/resources/data/yggdrasil/structure/rootbank"
        for name, factory in templates.OWN.items():
            with self.subTest(building=name):
                self.assertEqual(nbt.load(folder / (name + ".nbt")), factory().tree())


if __name__ == "__main__":
    unittest.main()
