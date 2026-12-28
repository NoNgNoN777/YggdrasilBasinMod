"""The new-world Rootbank (rootbank2): a town grown around the roots, for worlds born in 1.3.

The streets, civic buildings, workshops and waterfront keep their room plans, chests and work places from
templates.py and only change material and roof. The homes and the small trade lots are new. Nothing here changes a
byte of the old town: templates.py builds that on its own.
"""
import math

import templates
from templates import LEAVES, LOOT

WOOD = 'yggdrasil:yggdrasil_wood'
STRIPPED = 'yggdrasil:stripped_yggdrasil_wood'
PLANKS = 'yggdrasil:yggdrasil_planks'
STAIRS = 'yggdrasil:yggdrasil_stairs'
SLAB = 'yggdrasil:yggdrasil_slab'
FENCE = 'yggdrasil:yggdrasil_fence'
DOOR = 'yggdrasil:yggdrasil_door'
TRAPDOOR = 'yggdrasil:yggdrasil_trapdoor'
SWAP = {'dark_oak_planks': PLANKS, 'dark_oak_stairs': STAIRS, 'dark_oak_slab': SLAB, 'dark_oak_fence': FENCE,
        'dark_oak_door': DOOR, 'dark_oak_log': WOOD, 'stripped_dark_oak_log': STRIPPED}
# Roofs, always as the stem of a stairs/slab pair. Copper is waxed so the town keeps its colour.
GREEN = 'waxed_oxidized_cut_copper'
RED = 'mangrove'
BROWN = 'spruce'


class Build(templates.Build):
    """templates.Build writing the new palette, so the old building code can be reused unchanged."""
    wall = 'calcite'
    roof = GREEN

    def __init__(self, sx, sy, sz):
        super().__init__(sx, sy, sz)
        self.roofing = False

    def set(self, x, y, z, name, nbt=None, **props):
        short = name[len('minecraft:'):] if name.startswith('minecraft:') else name
        if self.roofing:
            if short == 'dark_oak_stairs':
                short = self.roof + '_stairs'
            elif short == 'dark_oak_slab':
                short = self.roof + '_slab'
            elif short == 'dark_oak_planks':
                short = self.wall
        name = SWAP.get(short, short)
        if name == 'mossy_cobblestone' and y == 1 and (x + z) % 3 == 0:
            name = 'stone_bricks'
        if nbt and nbt.get('id') == 'minecraft:jigsaw':
            nbt = dict(nbt)
            nbt['pool'] = nbt['pool'].replace('yggdrasil:rootbank/', 'yggdrasil:rootbank2/')
            state = nbt['final_state'].split(':', 1)[1]
            if state in SWAP:
                nbt['final_state'] = SWAP[state]
        super().set(x, y, z, name, nbt=nbt, **props)

    def gable(self, *args, **kwargs):
        self.roofing = True
        try:
            super().gable(*args, **kwargs)
        finally:
            self.roofing = False

    def frame(self, x0, x1, z0, z1, y0, y1, wall=None, post='stripped_dark_oak_log', base=None):
        super().frame(x0, x1, z0, z1, y0, y1, wall=wall or self.wall, post=post, base=base)

    def lamp_post(self, x, y, z):
        for k in range(3):
            self.set(x, y + k, z, FENCE)
        self.set(x, y + 3, z, 'shroomlight')
        self.set(x, y + 4, z, GREEN + '_slab', type='bottom', waterlogged='false')

    def connect(self):
        """As templates.Build.connect, knowing the new full blocks."""
        full = ('planks', 'log', 'wood', 'cobblestone', 'bricks', 'glass', 'shroomlight', 'wool', 'bookshelf', 'stone',
                'calcite', 'terracotta', 'copper')

        def solid(n):
            return n is not None and n.split(':')[1].endswith(full)

        for (x, y, z), (name, props, nbt) in list(self.cells.items()):
            fence, pane = name.endswith('_fence'), name.endswith('glass_pane')
            if not fence and not pane:
                continue
            out = {'waterlogged': 'false'}
            for side, dx, dz in (('north', 0, -1), ('south', 0, 1), ('west', -1, 0), ('east', 1, 0)):
                n = self.get(x + dx, y, z + dz)
                joins = solid(n) or n is not None and (fence and n.endswith('_fence') or pane and n.endswith('glass_pane'))
                out[side] = 'true' if joins else 'false'
            self.cells[(x, y, z)] = (name, out, nbt)


def reuse(factory, wall='calcite', roof=GREEN):
    """Run a building from templates.py with this module's Build in place of its own."""
    original = templates.Build
    before = Build.wall, Build.roof
    templates.Build = Build
    Build.wall, Build.roof = wall, roof
    try:
        return factory()
    finally:
        templates.Build = original
        Build.wall, Build.roof = before


def new(size, wall, roof):
    b = Build(*size)
    b.wall, b.roof = wall, roof
    return b


# ---------------------------------------------------------------- shared parts

def house(b, x0, x1, z0, z1, height=3):
    """Stone footing, plank floor, pale walls on wood posts, air inside."""
    b.fill(x0, 0, z0, x1, 0, z1, 'mossy_cobblestone')
    b.fill(x0 + 1, 0, z0 + 1, x1 - 1, 0, z1 - 1, PLANKS)
    b.frame(x0, x1, z0, z1, 1, height, base='mossy_cobblestone')


def windows(b, *cells):
    for x, y, z in cells:
        b.window(x, y, z)


def pot(b, z, flower):
    """A pot on the front strip, under a window."""
    b.set(0, 1, z, 'potted_' + flower)


def chimney(b, x, z, top):
    for y in range(1, top + 1):
        b.set(x, y, z, 'mossy_cobblestone' if y % 3 == 0 else 'cobblestone')


def lantern(b, x, y, z, hanging=True):
    b.set(x, y, z, 'lantern', hanging='true' if hanging else 'false', waterlogged='false')


def round_cells(b, cx, cz, radius):
    """(x, z, distance) of every column of a disc that fits the template."""
    for x in range(b.size[0]):
        for z in range(b.size[2]):
            d = math.hypot(x - cx, z - cz)
            if d <= radius:
                yield x, z, d


def toward(x, z, cx, cz):
    """The facing of a stair on a round roof: up towards the middle."""
    if abs(cx - x) >= abs(cz - z):
        return 'east' if cx > x else 'west'
    return 'south' if cz > z else 'north'


# ---------------------------------------------------------------- homes

def home_root_cottage():
    """One bed under a brown roof that two roots have grown over."""
    b = new((9, 10, 9), 'white_terracotta', BROWN)
    templates.front_strip(b, 4)
    house(b, 2, 7, 1, 7)
    b.fill(1, 0, 0, 8, 0, 0, 'grass_block', snowy='false')
    b.fill(1, 0, 8, 8, 0, 8, 'grass_block', snowy='false')
    b.set(1, 0, 4, 'dirt_path')
    b.door(2, 1, 4)
    b.fill(1, 1, 1, 1, 3, 7, 'air')
    windows(b, (2, 2, 2), (2, 2, 6), (3, 2, 1), (4, 2, 7), (7, 2, 4))
    b.gable(2, 7, 1, 7, 4, 'x', gable_wall='white_terracotta')
    # Two roots climbing onto the roof from opposite sides.
    for x, z0, z1 in ((4, 0, 8), (6, 8, 0)):
        b.fill(x, 1, z0, x, 4, z0, WOOD, axis='y')
        step = 1 if z1 > z0 else -1
        b.set(x, 5, z0 + step, WOOD, axis='z')
        b.set(x, 6, z0 + 2 * step, WOOD, axis='z')
    b.bed(5, 1, 2, 'east')
    b.container(6, 1, 6, 'barrel', 'up')
    b.set(5, 1, 6, 'crafting_table')
    chimney(b, 7, 6, 8)
    b.beam_lamp(4, 4, 4, 2, 6)
    pot(b, 2, 'poppy')
    pot(b, 6, 'fern')
    b.villager(3, 4)
    return b


def home_gallery():
    """Two storeys under green copper, with a gallery over the door. Beds stay downstairs within villagers' reach."""
    b = new((12, 15, 11), 'calcite', GREEN)
    templates.front_strip(b, 5)
    b.fill(1, 0, 0, 11, 0, 10, 'mossy_cobblestone')
    b.fill(1, 1, 0, 2, 4, 10, 'air')
    house(b, 3, 11, 0, 10, 4)
    b.frame(3, 11, 0, 10, 6, 8)
    b.fill(3, 5, 0, 11, 5, 10, STRIPPED, axis='x')
    b.fill(4, 5, 1, 10, 5, 9, PLANKS)
    b.door(3, 1, 5)
    windows(b, (3, 2, 2), (3, 2, 8), (7, 2, 0), (7, 2, 10), (11, 2, 5), (3, 7, 2), (3, 7, 8), (6, 7, 0), (8, 7, 10),
            (11, 7, 5))
    # The gallery: a floor over the front walk on two posts, railed, with a door onto it.
    b.fill(1, 5, 2, 2, 5, 8, PLANKS)
    for z in (2, 8):
        b.fill(1, 1, z, 1, 4, z, FENCE)
    for z in range(2, 9):
        b.set(1, 6, z, FENCE)
    for z in (2, 8):
        b.set(2, 6, z, FENCE)
    b.fill(2, 6, 3, 2, 8, 7, 'air')
    b.door(3, 6, 5)
    lantern(b, 1, 7, 2, False)
    lantern(b, 1, 7, 8, False)
    b.gable(3, 11, 0, 10, 9, 'x')
    templates.stair_flight(b, 5, 9)
    b.bed(9, 1, 1, 'east')
    b.bed(9, 1, 3, 'east', 'brown')
    b.bed(9, 1, 7, 'east', 'white')
    b.container(10, 1, 9, 'barrel', 'up')
    b.set(10, 1, 5, 'crafting_table')
    b.slab(6, 1, 3, 'top')
    lantern(b, 6, 4, 3)
    lantern(b, 8, 4, 6)
    for x in (4, 5, 6):
        b.set(x, 6, 1, 'bookshelf')
    b.set(10, 6, 3, 'loom', facing='west')
    b.fill(4, 8, 5, 10, 8, 5, STRIPPED, axis='x')
    lantern(b, 5, 7, 5)
    lantern(b, 9, 7, 5)
    pot(b, 3, 'blue_orchid')
    pot(b, 7, 'allium')
    b.villager(5, 4)
    b.villager(5, 6)
    return b


def home_bark_tower():
    """A round tower of bark under a red cone."""
    b = new((12, 16, 11), 'calcite', RED)
    templates.front_strip(b, 5)
    b.fill(1, 1, 0, 11, 15, 10, 'air')
    b.fill(1, 0, 0, 11, 0, 10, 'grass_block', snowy='false')
    b.set(1, 0, 5, 'dirt_path')
    cx, cz = 6, 5
    for x, z, d in round_cells(b, cx, cz, 4.3):
        b.set(x, 0, z, 'mossy_cobblestone' if d > 3.2 else PLANKS)
        for y in range(1, 7):
            if d > 3.2:
                b.set(x, y, z, 'mossy_cobblestone' if y == 1 else WOOD, **({} if y == 1 else {'axis': 'y'}))
    for y in (1, 2):
        b.set(2, y, cz, 'air')
    b.door(2, 1, cz)
    windows(b, (cx, 3, cz - 4), (cx, 3, cz + 4), (cx + 4, 3, cz), (cx, 5, cz - 4), (cx, 5, cz + 4), (cx - 4, 5, cz))
    radius, y = 5.2, 7
    while radius > .8:
        for x, z, d in round_cells(b, cx, cz, radius):
            if d > radius - 1.3:
                b.stairs(x, y, z, toward(x, z, cx, cz), block=RED + '_stairs')
        radius -= 1.0
        y += 1
    b.fill(cx, y - 1, cz, cx, y, cz, FENCE)
    b.set(cx, y + 1, cz, 'shroomlight')
    b.fill(cx - 3, 6, cz, cx + 3, 6, cz, STRIPPED, axis='x')
    lantern(b, cx, 5, cz)
    b.bed(7, 1, 3, 'east')
    b.bed(7, 1, 7, 'east', 'red')
    b.container(8, 1, 5, 'barrel', 'up')
    b.set(5, 1, 7, 'crafting_table')
    b.set(5, 1, 3, 'smoker', facing='south', lit='false', nbt={'id': 'minecraft:smoker'})
    pot(b, 2, 'cornflower')
    pot(b, 8, 'oxeye_daisy')
    b.villager(4, 5)
    return b


def home_stump():
    """A home hollowed out of an old stump, its rim still ragged and green."""
    b = new((11, 9, 11), 'birch_planks', BROWN)
    templates.front_strip(b, 5)
    b.fill(1, 1, 0, 10, 8, 10, 'air')
    b.fill(1, 0, 0, 10, 0, 10, 'grass_block', snowy='false')
    b.set(1, 0, 5, 'dirt_path')
    cx, cz = 6, 5
    for x, z, d in round_cells(b, cx, cz, 4.4):
        b.set(x, 0, z, 'mossy_cobblestone' if d > 3.1 else PLANKS)
        if d > 3.1:
            top = 5 + (x * 7 + z * 13) % 3
            b.fill(x, 1, z, x, top, z, WOOD, axis='y')
        else:
            b.set(x, 4, z, STRIPPED, axis='y')
            if (x + z) % 2 == 0:
                b.set(x, 5, z, 'moss_carpet')
    b.set(cx, 4, cz, 'shroomlight')
    for y in (1, 2):
        b.set(2, y, cz, 'air')
    b.door(2, 1, cz)
    for z, y in ((3, 1), (7, 1), (3, 2), (7, 2)):
        b.set(1, y, z, LEAVES)
    for z in (4, 5, 6):
        b.set(1, 3, z, LEAVES)
    windows(b, (cx, 2, cz - 4), (cx, 2, cz + 4), (cx + 4, 2, cz))
    b.bed(7, 1, 3, 'east')
    b.container(8, 1, 6, 'barrel', 'up')
    b.set(6, 1, 7, 'crafting_table')
    b.villager(4, 5)
    return b


def home_twin_gable():
    """Two roofs side by side, a kitchen under one and the beds under the other, a garden between them and the street."""
    b = new((10, 11, 11), 'birch_planks', GREEN)
    templates.front_strip(b, 5)
    b.fill(1, 1, 0, 2, 3, 10, 'air')
    b.fill(1, 0, 0, 2, 0, 10, 'grass_block', snowy='false')
    b.set(1, 0, 5, 'dirt_path')
    b.set(2, 0, 5, 'dirt_path')
    house(b, 3, 9, 0, 10)
    b.door(3, 1, 5)
    windows(b, (3, 2, 2), (3, 2, 8), (6, 2, 0), (6, 2, 10), (9, 2, 3), (9, 2, 7))
    b.gable(3, 9, 0, 5, 4, 'x', gable_wall='birch_planks')
    b.gable(3, 9, 5, 10, 4, 'x', gable_wall='birch_planks')
    b.fill(3, 4, 5, 9, 4, 5, STRIPPED, axis='x')
    b.set(6, 4, 5, 'shroomlight')
    lantern(b, 6, 3, 2)
    lantern(b, 6, 3, 8)
    b.bed(7, 1, 7, 'east')
    b.bed(7, 1, 9, 'east', 'brown')
    b.set(8, 1, 1, 'smoker', facing='west', lit='false', nbt={'id': 'minecraft:smoker'})
    b.set(8, 1, 2, 'crafting_table')
    b.container(8, 1, 3, 'barrel', 'up')
    b.slab(5, 1, 2, 'top')
    for z, plant in ((1, 'pumpkin'), (2, 'melon'), (9, 'composter')):
        b.set(2, 1, z, plant, **({'level': 0} if plant == 'composter' else {}))
    b.set(2, 1, 8, 'hay_block', axis='y')
    pot(b, 2, 'poppy')
    pot(b, 8, 'allium')
    b.villager(4, 4)
    b.villager(4, 6)
    return b


def home_stilt():
    """A home on posts with the firewood underneath; three steps climb to the door."""
    b = new((12, 13, 9), 'white_terracotta', BROWN)
    templates.front_strip(b, 4)
    b.fill(1, 1, 0, 11, 12, 8, 'air')
    b.fill(1, 0, 0, 11, 0, 8, 'grass_block', snowy='false')
    b.set(1, 0, 4, 'dirt_path')
    for x in (4, 7, 11):
        for z in (0, 8):
            b.fill(x, 1, z, x, 2, z, STRIPPED, axis='y')
    b.fill(4, 3, 0, 11, 3, 8, PLANKS)
    for k in range(3):                              # the stair, solid underneath
        b.stairs(1 + k, 1 + k, 4, 'east', block=STAIRS)
        for y in range(1, 1 + k):
            b.set(1 + k, y, 4, PLANKS)
    b.frame(4, 11, 0, 8, 4, 6)
    b.door(4, 4, 4)
    windows(b, (4, 5, 2), (4, 5, 6), (7, 5, 0), (7, 5, 8), (11, 5, 4))
    b.gable(4, 11, 0, 8, 7, 'x', gable_wall='white_terracotta')
    b.fill(5, 7, 4, 10, 7, 4, STRIPPED, axis='x')
    b.set(7, 7, 4, 'shroomlight')
    b.bed(9, 4, 2, 'east')
    b.bed(9, 4, 6, 'east', 'brown')
    b.container(10, 4, 4, 'barrel', 'up')
    b.set(5, 4, 1, 'crafting_table')
    for x in (8, 9, 10):                            # firewood under the floor
        b.fill(x, 1, 1, x, 1 + x % 2, 2, WOOD, axis='z')
    b.set(5, 1, 7, 'campfire', facing='north', lit='false', signal_fire='false', waterlogged='false',
          nbt={'id': 'minecraft:campfire'})
    lantern(b, 6, 2, 4)
    b.villager(6, 4, y=3)
    return b


def home_garden():
    """A low house with a garden on its roof."""
    b = new((10, 8, 9), 'calcite', GREEN)
    templates.front_strip(b, 4)
    house(b, 1, 9, 0, 8)
    b.door(1, 1, 4)
    windows(b, (1, 2, 2), (1, 2, 6), (4, 2, 0), (6, 2, 0), (4, 2, 8), (6, 2, 8), (9, 2, 4))
    b.fill(1, 4, 0, 9, 4, 8, STRIPPED, axis='x')
    b.fill(2, 4, 1, 8, 4, 7, 'grass_block', snowy='false')
    plants = ('poppy', 'fern', 'oxeye_daisy', 'cornflower', 'allium', 'azure_bluet')
    for x in range(2, 9):
        for z in range(1, 8):
            if (x * 3 + z * 5) % 4 == 0:
                b.set(x, 5, z, plants[(x + z) % len(plants)])
    for x in range(1, 10):
        for z in range(9):
            if x in (1, 9) or z in (0, 8):
                b.set(x, 5, z, FENCE)
    b.set(5, 4, 4, 'shroomlight')
    b.bed(7, 1, 2, 'east')
    b.container(8, 1, 7, 'barrel', 'up')
    b.set(7, 1, 7, 'crafting_table')
    b.slab(5, 1, 6, 'top')
    pot(b, 2, 'azure_bluet')
    pot(b, 6, 'fern')
    b.villager(3, 4)
    return b


def home_long_eaves():
    """A long house whose roof reaches out over a porch."""
    b = new((11, 11, 11), 'birch_planks', RED)
    templates.front_strip(b, 5)
    b.fill(1, 1, 0, 3, 3, 10, 'air')
    b.fill(1, 0, 0, 3, 0, 10, PLANKS)
    house(b, 4, 10, 0, 10)
    b.door(4, 1, 5)
    windows(b, (4, 2, 2), (4, 2, 8), (7, 2, 0), (7, 2, 10), (10, 2, 3), (10, 2, 7))
    for z in (0, 5, 10):
        if z != 5:
            b.fill(1, 1, z, 1, 3, z, FENCE)
    for z in range(11):                             # the porch roof, rising to the wall
        b.stairs(1, 4, z, 'east', block=RED + '_stairs')
        b.slab(2, 4, z, 'top', block=RED + '_slab')
        b.stairs(3, 5, z, 'east', block=RED + '_stairs')
    b.gable(4, 10, 0, 10, 4, 'z', gable_wall='birch_planks')
    lantern(b, 2, 3, 2)
    lantern(b, 2, 3, 8)
    b.fill(5, 4, 5, 9, 4, 5, STRIPPED, axis='x')
    b.set(7, 4, 5, 'shroomlight')
    b.bed(8, 1, 1, 'east')
    b.bed(8, 1, 3, 'east', 'brown')
    b.bed(8, 1, 9, 'east', 'white')
    b.container(9, 1, 5, 'barrel', 'up')
    b.set(9, 1, 7, 'crafting_table')
    b.slab(6, 1, 7, 'top')
    b.stairs(2, 1, 1, 'north', block=STAIRS)
    b.set(2, 1, 9, 'composter', level=0)
    b.villager(5, 4)
    b.villager(5, 6)
    return b


# ---------------------------------------------------------------- the small trades of the mixed lots

def root_farm():
    """Two beds of wheat and carrots along a water channel, walled by roots, with the composter the farmer works at."""
    b = new((9, 5, 9), 'calcite', GREEN)
    templates.front_strip(b, 4)
    b.fill(1, 1, 0, 8, 4, 8, 'air')
    b.fill(1, 0, 0, 8, 0, 8, WOOD, axis='x')
    for x in range(2, 8):
        for z in range(1, 8):
            if z == 4:
                b.set(x, 0, z, 'water', level=0)
            else:
                b.set(x, 0, z, 'farmland', moisture=7)
                b.set(x, 1, z, 'wheat' if z < 4 else 'carrots', age=(x + z) % 4)
    b.set(1, 1, 1, 'composter', level=0)
    b.set(1, 0, 4, 'dirt_path')
    b.lamp_post(8, 0, 8)
    b.lamp_post(8, 0, 0)
    return b


def map_house():
    """The cartographer's study."""
    b = new((8, 9, 9), 'calcite', GREEN)
    templates.front_strip(b, 4)
    house(b, 1, 7, 1, 7)
    b.door(1, 1, 4)
    windows(b, (1, 2, 2), (1, 2, 6), (4, 2, 1), (4, 2, 7), (7, 2, 4))
    b.gable(1, 7, 1, 7, 4, 'x')
    b.set(6, 1, 4, 'cartography_table')
    b.set(6, 1, 2, 'bookshelf')
    b.set(6, 2, 2, 'bookshelf')
    b.container(6, 1, 6, 'barrel', 'up')
    b.slab(4, 1, 6, 'top')
    b.beam_lamp(4, 4, 4, 2, 6)
    pot(b, 2, 'cornflower')
    return b


def shrine():
    """An open shrine under a red cone, with the brewing stand the cleric works at."""
    b = new((10, 10, 9), 'calcite', RED)
    templates.front_strip(b, 4)
    b.fill(1, 1, 0, 9, 9, 8, 'air')
    b.fill(1, 0, 0, 9, 0, 8, 'grass_block', snowy='false')
    cx, cz = 5, 4
    b.fill(1, 0, 4, 2, 0, 4, 'dirt_path')
    for x, z, d in round_cells(b, cx, cz, 3.4):
        b.set(x, 0, z, 'mossy_cobblestone' if d > 2.3 else 'stone_bricks')
    for x, z in ((3, 2), (7, 2), (3, 6), (7, 6)):
        b.fill(x, 1, z, x, 3, z, STRIPPED, axis='y')
    radius, y = 3.8, 4
    while radius > .8:
        for x, z, d in round_cells(b, cx, cz, radius):
            if d > radius - 1.3:
                b.stairs(x, y, z, toward(x, z, cx, cz), block=RED + '_stairs')
        radius -= 1.0
        y += 1
    b.set(cx, y - 1, cz, 'shroomlight')
    b.set(6, 1, 4, 'brewing_stand', has_bottle_0='false', has_bottle_1='false', has_bottle_2='false',
          nbt={'id': 'minecraft:brewing_stand'})
    b.set(6, 1, 3, 'cauldron')
    b.set(6, 1, 5, 'flowering_azalea')
    lantern(b, 3, 1, 1, False)
    return b


def mason_yard():
    """Cut and uncut stone around the stonecutter the mason works at."""
    b = new((9, 6, 9), 'calcite', GREEN)
    templates.front_strip(b, 4)
    b.fill(1, 1, 0, 8, 5, 8, 'air')
    for x in range(1, 9):
        for z in range(9):
            b.set(x, 0, z, 'gravel' if (x + z) % 4 == 0 else 'cobblestone')
    b.set(5, 1, 4, 'stonecutter', facing='west')
    for x, z, h, name in ((7, 1, 3, 'stone_bricks'), (7, 2, 2, 'stone_bricks'), (6, 1, 1, 'calcite'),
                          (7, 7, 2, 'calcite'), (6, 7, 1, 'mossy_cobblestone'), (2, 7, 1, 'stone_bricks')):
        b.fill(x, 1, z, x, h, z, name)
    for x, z in ((3, 1), (3, 7), (8, 1), (8, 7)):
        b.fill(x, 1, z, x, 3, z, FENCE)
    b.fill(3, 4, 1, 8, 4, 1, SLAB, type='bottom', waterlogged='false')
    b.fill(3, 4, 7, 8, 4, 7, SLAB, type='bottom', waterlogged='false')
    b.lamp_post(2, 1, 1)
    return b


# ---------------------------------------------------------------- reused buildings with a touch of their own

def plaza(size='market', trade=None):
    """The bell plaza with a well under a root and plank inlays in the paths."""
    b = reuse(lambda: templates.plaza(size, trade))
    mid = templates.PLAZA // 2
    for x in range(templates.PLAZA):
        for z in range(templates.PLAZA):
            if b.get(x, 0, z) == 'minecraft:dirt_path' and (x + z) % 3 == 0:
                b.set(x, 0, z, PLANKS)
    for x in (8, 9, 10):
        for z in (8, 9, 10):
            if (x, z) == (9, 9):
                b.set(x, 0, z, 'water', level=0)
            else:
                b.set(x, 1, z, 'mossy_cobblestone_wall', up='true', waterlogged='false',
                      **{side: 'none' for side in ('north', 'south', 'east', 'west')})
    b.set(9, 1, 8, 'air')
    for x, z in ((8, 8), (10, 10)):
        b.fill(x, 2, z, x, 3, z, FENCE)
    for x, z in ((8, 8), (9, 8), (9, 9), (10, 9), (10, 10)):
        b.set(x, 4, z, WOOD, axis='x')
    b.set(9, 5, 9, LEAVES)
    lantern(b, 9, 3, 9)
    return b


def arm(civic, size='market', trade=None):
    b = reuse(lambda: templates.arm('yggdrasil:rootbank/' + civic, size, trade))
    for x in range(b.size[0]):
        if x % 5 == 2 and b.get(x, 0, 1) == 'minecraft:dirt_path':
            b.set(x, 0, 1, PLANKS)
    return b


def workshop(trade):
    wall, roof = {'sawmill': ('birch_planks', BROWN), 'smithy': ('calcite', GREEN),
                  'weavery': ('white_terracotta', RED)}[trade]
    b = reuse(lambda: templates.workshop(trade), wall, roof)
    if trade == 'smithy':                           # the forge smokes
        b.set(10, 9, 8, 'campfire', facing='north', lit='true', signal_fire='false', waterlogged='false',
              nbt={'id': 'minecraft:campfire'})
    elif trade == 'sawmill':                        # a taller log stack
        b.set(0, 2, 8, STRIPPED, axis='z')
        b.set(0, 2, 9, STRIPPED, axis='z')
    else:                                           # cloth hung out to dry
        for z, colour in ((3, 'red'), (7, 'light_blue')):
            b.fill(0, 1, z, 0, 2, z, FENCE)
            b.set(0, 3, z, colour + '_wool')
    return b


OWN = {'plaza': plaza}
for _civic in ('hall', 'market', 'warehouse', 'special'):
    OWN['arm_' + _civic] = (lambda c: lambda: arm(templates.ARMS[c]))(_civic)
OWN['trade_hall'] = lambda: reuse(templates.trade_hall, 'calcite', GREEN)
OWN['market'] = lambda: reuse(templates.market)
OWN['warehouse'] = lambda: reuse(templates.warehouse, 'birch_planks', BROWN)
OWN['manor'] = lambda: reuse(templates.manor, 'white_terracotta', GREEN)
OWN['archive'] = lambda: reuse(templates.archive, 'calcite', GREEN)
OWN['boatyard'] = lambda: reuse(templates.boatyard)
OWN['net_rack'] = lambda: reuse(templates.net_rack)
OWN['cargo_yard'] = lambda: reuse(templates.cargo_yard)
OWN['signal_tower'] = lambda: reuse(templates.signal_tower, 'white_terracotta', RED)
for _home in (home_root_cottage, home_gallery, home_bark_tower, home_stump, home_twin_gable, home_stilt, home_garden,
              home_long_eaves, root_farm, map_house, shrine, mason_yard):
    OWN[_home.__name__] = _home
for _trade in templates.TRADES:
    OWN['workshop_' + _trade] = (lambda t: lambda: workshop(t))(_trade)
    for _size in ('craft', 'port'):
        OWN['plaza_%s_%s' % (_size, _trade)] = (lambda s, t: lambda: plaza(s, t))(_size, _trade)
        for _arm, _civic in templates.ARMS.items():
            OWN['arm_%s_%s_%s' % (_size, _trade, _arm)] = (lambda s, t, c: lambda: arm(c, s, t))(_size, _trade, _civic)

# Pools of the new town. Home weights keep beds and villagers per town within 15% of the old town's mix.
DWELLINGS = [('home_root_cottage', 3), ('home_gallery', 2), ('home_bark_tower', 2), ('home_stump', 3),
             ('home_twin_gable', 4), ('home_stilt', 2), ('home_garden', 3), ('home_long_eaves', 2)]
MIXED = [('home_root_cottage', 3), ('home_twin_gable', 3), ('root_farm', 6), ('map_house', 2), ('shrine', 2),
         ('mason_yard', 2)]
