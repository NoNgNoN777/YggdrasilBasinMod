"""The Rootbank town's own structure templates, written block by block, and the geometry of its lots.

Layout (see PLAN-ROOTBANK-TOWN.md): a 13 x 13 plaza on the pad centre and four identical-sized arms in a pinwheel.
Each arm is a 3-wide street with six lots at fixed positions: one civic lot and two dwelling lots on one side, two
dwelling lots and one mixed lot on the other. Every lot is filled by the real jigsaw, so a village always has one of
each civic building and 16-20 dwellings.

Lot buildings face west: x is depth away from the street (x = 0 is the front strip that holds the entrance jigsaw),
z runs along the street. y = 0 is the floor, flush with the street.
"""

PLAZA = 13
ARM_START = PLAZA // 2 + 1          # distance from the plaza centre to the first arm column
ARM_LENGTH = 40
# (distance from the plaza centre, side) of every lot. Side 'a' is clockwise-first in the pinwheel and starts next to
# the plaza; side 'b' starts further out so that it never meets side 'a' of the neighbouring arm.
LOTS = [(14, 'a', 'civic'), (27, 'a', 'dwelling'), (38, 'a', 'dwelling'),
        (22, 'b', 'dwelling'), (33, 'b', 'dwelling'), (44, 'b', 'mixed')]
# Largest building each lot kind takes: (blocks before the entrance, blocks after it, depth).
LIMITS = {'civic': (6, 6, 14), 'dwelling': (5, 5, 12), 'mixed': (5, 5, 12)}
LAMPS = [(1, 'a'), (21, 'b'), (34, 'a')]          # arm columns that carry a root lamp


class Build:
    """A structure being assembled: positions without a block are left as the world made them."""

    def __init__(self, sx, sy, sz):
        self.size = (sx, sy, sz)
        self.cells = {}

    def set(self, x, y, z, name, nbt=None, **props):
        sx, sy, sz = self.size
        assert 0 <= x < sx and 0 <= y < sy and 0 <= z < sz, (x, y, z, self.size, name)
        if ':' not in name:
            name = 'minecraft:' + name
        self.cells[(x, y, z)] = (name, {k: str(v) for k, v in props.items()}, nbt)

    def get(self, x, y, z):
        c = self.cells.get((x, y, z))
        return c[0] if c else None

    def fill(self, x0, y0, z0, x1, y1, z1, name, **props):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.set(x, y, z, name, **props)

    def jigsaw(self, x, y, z, orientation, name, target, pool, final):
        self.set(x, y, z, 'jigsaw', orientation=orientation, nbt={
            'id': 'minecraft:jigsaw', 'name': name, 'target': target, 'pool': pool, 'final_state': final,
            'joint': 'rollable' if orientation.startswith(('up', 'down')) else 'aligned'})

    def villager(self, x, z, final='minecraft:dark_oak_planks', y=0):
        self.jigsaw(x, y, z, 'up_north', 'minecraft:bottom', 'minecraft:bottom', 'minecraft:village/plains/villagers', final)

    def entrance(self, z):
        """The jigsaw a street lot connects to, in the front strip."""
        self.jigsaw(0, 1, z, 'west_up', 'minecraft:building_entrance', 'minecraft:building_entrance', 'minecraft:empty',
                    'minecraft:air')

    def bed(self, x, y, z, facing, colour='green'):
        """Foot at (x,y,z), head one block towards facing."""
        dx, dz = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}[facing]
        for part, k in (('foot', 0), ('head', 1)):
            self.set(x + dx * k, y, z + dz * k, colour + '_bed', facing=facing, part=part, occupied='false',
                     nbt={'id': 'minecraft:bed'})

    def door(self, x, y, z, facing='east'):
        for half, k in (('lower', 0), ('upper', 1)):
            self.set(x, y + k, z, 'dark_oak_door', facing=facing, half=half, hinge='left', open='false', powered='false')

    def container(self, x, y, z, name, facing, loot=None):
        kind = 'minecraft:' + name
        nbt = {'id': kind}
        if loot:
            nbt['LootTable'] = loot
        if name == 'barrel':
            self.set(x, y, z, name, facing=facing, open='false', nbt=nbt)
        else:
            self.set(x, y, z, name, facing=facing, type='single', waterlogged='false', nbt=nbt)

    def lamp_post(self, x, y, z):
        for k in range(3):
            self.set(x, y + k, z, 'dark_oak_fence')
        self.set(x, y + 3, z, 'shroomlight')
        self.set(x, y + 4, z, 'dark_oak_slab', type='bottom', waterlogged='false')

    def stairs(self, x, y, z, facing, half='bottom', block='dark_oak_stairs'):
        self.set(x, y, z, block, facing=facing, half=half, shape='straight', waterlogged='false')

    def slab(self, x, y, z, kind='bottom', block='dark_oak_slab'):
        self.set(x, y, z, block, type=kind, waterlogged='false')

    def gable(self, x0, x1, z0, z1, y, ridge, gable_wall='dark_oak_planks'):
        """A pitched dark oak roof over x0..x1 / z0..z1 starting at y, with the ridge running along axis `ridge`."""
        a0, a1 = (z0, z1) if ridge == 'x' else (x0, x1)
        low, high = ('south', 'north') if ridge == 'x' else ('east', 'west')
        b0, b1 = (x0, x1) if ridge == 'x' else (z0, z1)

        def put(a, b, yy, f):
            x, z = (b, a) if ridge == 'x' else (a, b)
            f(x, yy, z)

        k = 0
        while a0 + k <= a1 - k:
            lo, hi = a0 + k, a1 - k
            for b in range(b0, b1 + 1):
                if lo == hi:
                    put(lo, b, y + k, lambda x, yy, z: self.slab(x, yy, z))
                else:
                    put(lo, b, y + k, lambda x, yy, z: self.stairs(x, yy, z, low))
                    put(hi, b, y + k, lambda x, yy, z: self.stairs(x, yy, z, high))
            # Gable ends sit one block in from the roof's overhang; the loft above the walls stays hollow.
            for a in range(lo + 1, hi):
                for b in range(b0, b1 + 1):
                    wall = b in (b0 + 1, b1 - 1)
                    put(a, b, y + k, lambda x, yy, z: self.set(x, yy, z, gable_wall if wall else 'air'))
            k += 1

    def frame(self, x0, x1, z0, z1, y0, y1, wall='dark_oak_planks', post='stripped_dark_oak_log', base=None):
        """Walls with posts at the corners, a stone course at the bottom when base is given, air inside."""
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                for y in range(y0, y1 + 1):
                    ex, ez = x in (x0, x1), z in (z0, z1)
                    if ex and ez:
                        self.set(x, y, z, post, axis='y')
                    elif ex or ez:
                        self.set(x, y, z, base if base and y == y0 else wall)
                    else:
                        self.set(x, y, z, 'air')

    def beam_lamp(self, x, y, z, z0, z1):
        """A Shroomlight set in a tie beam across z0..z1."""
        self.fill(x, y, z0, x, y, z1, 'stripped_dark_oak_log', axis='z')
        self.set(x, y, z, 'shroomlight')

    def window(self, x, y, z):
        self.set(x, y, z, 'glass_pane')

    # ------------------------------------------------------------ finishing

    def connect(self):
        """Templates are placed with their block states as written, so fences and panes are joined here."""
        full = ('planks', 'log', 'cobblestone', 'bricks', 'glass', 'shroomlight', 'wool', 'bookshelf', 'stone')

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

    def tree(self):
        self.connect()
        palette, index, blocks = [], {}, []
        for pos in sorted(self.cells, key=lambda p: (p[1], p[0], p[2])):
            name, props, nbt = self.cells[pos]
            if name.endswith('yggdrasil_leaves'):
                props = {'distance': '7', 'persistent': 'true', 'waterlogged': 'false'}
            key = (name, tuple(sorted(props.items())))
            if key not in index:
                index[key] = len(palette)
                entry = {'Name': name}
                if props:
                    entry['Properties'] = dict(sorted(props.items()))
                palette.append(entry)
            b = {'pos': list(pos), 'state': index[key]}
            if nbt:
                b['nbt'] = nbt
            blocks.append(b)
        return {'DataVersion': 3955, 'size': list(self.size), 'palette': palette, 'blocks': blocks, 'entities': []}


LEAVES = 'yggdrasil:yggdrasil_leaves'


# ---------------------------------------------------------------- streets

def plaza():
    b = Build(PLAZA, 7, PLAZA)
    mid = PLAZA // 2
    b.fill(0, 1, 0, PLAZA - 1, 6, PLAZA - 1, 'air')
    for x in range(PLAZA):
        for z in range(PLAZA):
            cross = abs(x - mid) <= 1 or abs(z - mid) <= 1
            ring = max(abs(x - mid), abs(z - mid))
            b.set(x, 0, z, 'dirt_path' if cross and ring > 2 else 'mossy_cobblestone' if (x * 7 + z * 3) % 5 == 0 or ring == 2 else 'cobblestone')
    # The start jigsaw puts this column on the pad centre; the bell stands on it.
    b.jigsaw(mid, 0, mid, 'up_north', 'yggdrasil:center', 'minecraft:empty', 'minecraft:empty', 'minecraft:mossy_cobblestone')
    b.set(mid, 1, mid, 'mossy_cobblestone')
    b.set(mid, 2, mid, 'bell', attachment='floor', facing='north', powered='false', nbt={'id': 'minecraft:bell'})
    for x, z in ((1, 1), (1, PLAZA - 2), (PLAZA - 2, 1), (PLAZA - 2, PLAZA - 2)):
        b.lamp_post(x, 1, z)
    b.jigsaw(3, 0, 3, 'up_north', 'minecraft:bottom', 'minecraft:bottom', 'minecraft:village/common/iron_golem', 'minecraft:cobblestone')
    b.jigsaw(9, 0, 3, 'up_north', 'minecraft:bottom', 'minecraft:bottom', 'minecraft:village/common/cats', 'minecraft:cobblestone')
    b.jigsaw(3, 0, 9, 'up_north', 'minecraft:bottom', 'minecraft:bottom', 'minecraft:village/common/cats', 'minecraft:cobblestone')
    for pos, orientation, arm in (((PLAZA - 1, mid), 'east_up', 'hall'), ((0, mid), 'west_up', 'market'),
                                  ((mid, 0), 'north_up', 'warehouse'), ((mid, PLAZA - 1), 'south_up', 'special')):
        b.jigsaw(pos[0], 1, pos[1], orientation, 'yggdrasil:plaza', 'yggdrasil:arm', 'yggdrasil:rootbank/arm_' + arm,
                 'minecraft:air')
    return b


def arm(civic_pool):
    b = Build(ARM_LENGTH, 6, 3)
    b.fill(0, 1, 0, ARM_LENGTH - 1, 4, 2, 'air')
    b.fill(0, 0, 0, ARM_LENGTH - 1, 0, 2, 'dirt_path')
    b.jigsaw(0, 1, 1, 'west_up', 'yggdrasil:arm', 'yggdrasil:plaza', 'minecraft:empty', 'minecraft:air')
    for u, side, kind in LOTS:
        pool = civic_pool if kind == 'civic' else 'yggdrasil:rootbank/' + ('dwellings' if kind == 'dwelling' else 'mixed')
        z, orientation = (0, 'north_up') if side == 'a' else (2, 'south_up')
        b.jigsaw(u - ARM_START, 1, z, orientation, 'yggdrasil:lot', 'minecraft:building_entrance', pool, 'minecraft:air')
    for x, side in LAMPS:
        z = 0 if side == 'a' else 2
        b.set(x, 0, z, 'mossy_cobblestone')
        b.lamp_post(x, 1, z)
    return b


def garden_lamp():
    """The Rootbank lamp vanilla houses put in their gardens instead of the Plains one."""
    b = Build(1, 5, 1)
    b.jigsaw(0, 0, 0, 'down_south', 'minecraft:bottom', 'minecraft:bottom', 'minecraft:empty', 'minecraft:mossy_cobblestone')
    for y in (1, 2):
        b.set(0, y, 0, 'dark_oak_fence')
    b.set(0, 3, 0, 'shroomlight')
    b.slab(0, 4, 0)
    return b


# ---------------------------------------------------------------- dwellings

def front_strip(b, door_z):
    """The paved step between the street and the door."""
    for z in range(b.size[2]):
        b.set(0, 0, z, 'dirt_path' if z == door_z else 'grass_block', **({} if z == door_z else {'snowy': 'false'}))
        b.fill(0, 1, z, 0, 3, z, 'air')
    b.entrance(door_z)


def cottage_small():
    """One bed under a low root-leaf eave."""
    b = Build(8, 10, 7)
    front_strip(b, 3)
    b.fill(1, 0, 0, 7, 0, 6, 'mossy_cobblestone')
    b.fill(2, 0, 1, 6, 0, 5, 'dark_oak_planks')
    b.frame(1, 7, 0, 6, 1, 3, base='mossy_cobblestone')
    b.door(1, 1, 3)
    for x, y, z in ((1, 2, 1), (1, 2, 5), (4, 2, 0), (4, 2, 6), (7, 2, 3)):
        b.window(x, y, z)
    b.gable(1, 7, 0, 6, 4, 'x')
    b.bed(5, 1, 1, 'east')
    b.container(6, 1, 5, 'barrel', 'up')
    b.set(5, 1, 5, 'crafting_table')
    b.beam_lamp(4, 4, 3, 1, 5)
    b.set(0, 1, 1, LEAVES)
    b.set(0, 1, 5, LEAVES)
    b.villager(3, 3)
    return b


def cottage_family():
    """Two beds, a deeper plan and a chimney."""
    b = Build(9, 11, 9)
    front_strip(b, 4)
    b.fill(1, 0, 0, 8, 0, 8, 'mossy_cobblestone')
    b.fill(2, 0, 1, 7, 0, 7, 'dark_oak_planks')
    b.frame(1, 8, 0, 8, 1, 3, base='mossy_cobblestone')
    b.door(1, 1, 4)
    for x, y, z in ((1, 2, 2), (1, 2, 6), (4, 2, 0), (5, 2, 0), (4, 2, 8), (5, 2, 8), (8, 2, 4)):
        b.window(x, y, z)
    b.gable(1, 8, 0, 8, 4, 'x')
    b.bed(6, 1, 1, 'east')
    b.bed(6, 1, 7, 'east', 'brown')
    b.container(7, 1, 3, 'barrel', 'up')
    b.set(7, 1, 5, 'smoker', facing='west', lit='false', nbt={'id': 'minecraft:smoker'})
    b.set(7, 1, 4, 'crafting_table')
    for y in range(2, 10):
        b.set(8, y, 6, 'cobblestone')
    b.beam_lamp(4, 4, 4, 1, 7)
    b.set(0, 1, 2, LEAVES)
    b.set(0, 1, 6, LEAVES)
    b.villager(3, 3)
    b.villager(3, 5)
    return b


def cottage_tall():
    """A narrow two-storey house: two beds below (villagers cannot climb ladders) and a reading loft above."""
    b = Build(8, 13, 9)
    front_strip(b, 4)
    b.fill(1, 0, 1, 7, 0, 7, 'mossy_cobblestone')
    b.fill(2, 0, 2, 6, 0, 6, 'dark_oak_planks')
    for z in (0, 8):
        b.fill(1, 0, z, 7, 0, z, 'grass_block', snowy='false')
        b.fill(2, 1, z, 6, 1, z, LEAVES)
    b.frame(1, 7, 1, 7, 1, 3, base='mossy_cobblestone')
    b.frame(1, 7, 1, 7, 5, 7)
    b.fill(1, 4, 1, 7, 4, 7, 'stripped_dark_oak_log', axis='z')
    b.fill(2, 4, 2, 6, 4, 6, 'dark_oak_planks')
    b.door(1, 1, 4)
    for x, y, z in ((1, 2, 2), (1, 2, 6), (4, 2, 1), (4, 2, 7), (1, 6, 3), (1, 6, 5), (4, 6, 1), (4, 6, 7), (7, 6, 4)):
        b.window(x, y, z)
    b.gable(1, 7, 1, 7, 8, 'x')
    for y in range(1, 6):                                   # ladder against the back wall, up through the floor
        b.set(6, y, 4, 'ladder', facing='west', waterlogged='false')
    b.bed(4, 1, 2, 'east')
    b.bed(4, 1, 6, 'east', 'brown')
    b.container(6, 5, 6, 'barrel', 'up')
    for x in (2, 3, 4):
        b.set(x, 5, 2, 'bookshelf')
    b.set(3, 5, 6, 'crafting_table')
    b.beam_lamp(4, 8, 4, 2, 6)
    b.set(4, 3, 4, 'lantern', hanging='true', waterlogged='false')
    b.villager(3, 4)
    b.villager(3, 5)
    return b


# ---------------------------------------------------------------- civic buildings

def trade_hall():
    """Two storeys: the market floor below, the harbourmaster's room and maps above, a steep roof."""
    b = Build(13, 17, 13)
    front_strip(b, 6)
    b.fill(1, 0, 0, 12, 0, 12, 'mossy_cobblestone')
    b.fill(2, 0, 1, 11, 0, 11, 'dark_oak_planks')
    b.frame(1, 12, 0, 12, 1, 4, base='mossy_cobblestone')
    b.frame(1, 12, 0, 12, 6, 8)
    b.fill(1, 5, 0, 12, 5, 12, 'stripped_dark_oak_log', axis='x')
    b.fill(2, 5, 1, 11, 5, 11, 'dark_oak_planks')
    for z in (4, 8):                                        # inner front posts and the wide doorway
        b.fill(1, 1, z, 1, 4, z, 'stripped_dark_oak_log', axis='y')
        b.fill(1, 6, z, 1, 8, z, 'stripped_dark_oak_log', axis='y')
    b.door(1, 1, 6)
    b.door(1, 1, 5)
    b.door(1, 1, 7)
    for z in (2, 10):
        for y in (2, 3):
            b.window(1, y, z)
        b.window(1, 7, z)
    b.window(1, 7, 6)
    for x in (4, 5, 8, 9):
        for z in (0, 12):
            b.window(x, 2, z)
            b.window(x, 3, z)
            b.window(x, 7, z)
    for z in (3, 6, 9):
        b.window(12, 2, z)
        b.window(12, 7, z)
    b.gable(1, 12, 0, 12, 9, 'x')
    b.window(2, 11, 6)
    # Stairs along the south wall, climbing away from the street.
    for k in range(5):
        x = 5 + k
        b.stairs(x, 1 + k, 11, 'east')
        for y in range(1, 1 + k):
            b.set(x, y, 11, 'dark_oak_planks')
    for x in range(6, 10):
        b.set(x, 5, 11, 'air')
    for x in range(5, 10):
        b.set(x, 6, 10, 'dark_oak_fence')
    # Market floor: a counter, goods and two work places.
    for z in (3, 4, 8):
        b.slab(7, 1, z, 'top')
    b.container(10, 1, 2, 'barrel', 'up')
    b.container(10, 2, 2, 'barrel', 'west')
    b.container(11, 1, 2, 'barrel', 'up')
    b.container(11, 1, 3, 'barrel', 'up')
    b.set(11, 1, 8, 'composter', level=0)
    b.set(3, 1, 1, 'lectern', facing='south', has_book='false', powered='false', nbt={'id': 'minecraft:lectern'})
    for x, z in ((4, 6), (9, 6)):
        b.set(x, 4, z, 'lantern', hanging='true', waterlogged='false')
    # Harbourmaster's room.
    b.set(10, 6, 5, 'cartography_table')
    b.set(10, 6, 6, 'dark_oak_planks')
    b.set(10, 6, 7, 'cartography_table')
    for z in (1, 2, 3):
        b.set(11, 6, z, 'bookshelf')
        b.set(11, 7, z, 'bookshelf')
    b.container(11, 6, 6, 'chest', 'west')
    b.stairs(9, 6, 6, 'west')
    for x, z in ((4, 6), (9, 6)):
        b.set(x, 8, z, 'lantern', hanging='true', waterlogged='false')
    b.fill(2, 8, 6, 11, 8, 6, 'stripped_dark_oak_log', axis='x')
    for z in (2, 10):
        b.set(0, 4, z, 'dark_oak_fence')
        b.set(0, 3, z, 'lantern', hanging='true', waterlogged='false')
    b.villager(4, 3)
    return b


def market():
    """An open square of four covered stalls."""
    b = Build(13, 7, 13)
    front_strip(b, 6)
    b.fill(1, 1, 0, 12, 6, 12, 'air')
    for x in range(1, 13):
        for z in range(13):
            b.set(x, 0, z, 'dirt_path' if z in (5, 6, 7) or x in (6, 7) else 'mossy_cobblestone' if (x + 2 * z) % 4 == 0 else 'cobblestone')
    for x0, z0, colour in ((2, 1, 'red'), (9, 1, 'yellow'), (2, 8, 'green'), (9, 8, 'blue')):
        for x in (x0, x0 + 2):
            for z in (z0, z0 + 3):
                b.fill(x, 1, z, x, 3, z, 'dark_oak_fence')
        for x in range(x0, x0 + 3):
            for z in range(z0, z0 + 4):
                b.set(x, 4, z, (colour if (z - z0) % 2 == 0 else 'white') + '_wool')
        b.set(x0 + 1, 3, z0 + 1, 'lantern', hanging='true', waterlogged='false')
    b.container(2, 1, 2, 'barrel', 'up')
    b.set(2, 1, 3, 'composter', level=0)
    b.container(4, 1, 9, 'barrel', 'up')
    b.set(4, 1, 10, 'smoker', facing='west', lit='false', nbt={'id': 'minecraft:smoker'})
    b.container(11, 1, 2, 'barrel', 'up')
    b.set(11, 1, 3, 'fletching_table')
    b.container(11, 1, 9, 'barrel', 'up')
    b.set(11, 1, 10, 'cauldron')
    b.set(6, 1, 1, 'pumpkin')
    b.set(7, 1, 1, 'melon')
    b.set(6, 1, 11, 'hay_block', axis='y')
    b.set(7, 1, 11, 'hay_block', axis='x')
    b.villager(3, 6, 'minecraft:dirt_path')
    return b


def warehouse():
    """A tall open-fronted store of cargo."""
    b = Build(12, 12, 13)
    front_strip(b, 6)
    b.fill(1, 0, 0, 11, 0, 12, 'mossy_cobblestone')
    b.fill(2, 0, 1, 10, 0, 11, 'dark_oak_planks')
    b.frame(1, 11, 0, 12, 1, 4, base='mossy_cobblestone')
    b.fill(1, 1, 4, 1, 3, 8, 'air')
    for z in (3, 9):
        b.fill(1, 1, z, 1, 4, z, 'stripped_dark_oak_log', axis='y')
    for x in (4, 8):
        for z in (0, 12):
            b.window(x, 3, z)
    b.window(11, 3, 4)
    b.window(11, 3, 8)
    b.gable(1, 11, 0, 12, 5, 'x')
    for z in (1, 2, 10, 11):
        for x in (8, 9, 10):
            b.container(x, 1, z, 'barrel', 'up')
            if x > 8 and z in (1, 11):
                b.container(x, 2, z, 'barrel', 'west')
    b.set(10, 1, 5, 'hay_block', axis='z')
    b.set(10, 1, 6, 'hay_block', axis='z')
    b.set(10, 2, 5, 'hay_block', axis='x')
    b.set(10, 1, 8, 'stonecutter', facing='west')
    b.set(3, 1, 1, 'grindstone', face='floor', facing='south')
    b.fill(2, 4, 6, 10, 4, 6, 'stripped_dark_oak_log', axis='x')
    for x in (4, 8):
        b.set(x, 3, 6, 'lantern', hanging='true', waterlogged='false')
    b.villager(4, 4)
    return b


def commons():
    """A walled garden with benches round an old root."""
    b = Build(12, 8, 13)
    front_strip(b, 6)
    b.fill(1, 1, 0, 11, 7, 12, 'air')
    for x in range(1, 12):
        for z in range(13):
            if z == 6 or (x - 6) ** 2 + (z - 6) ** 2 <= 10:
                b.set(x, 0, z, 'dirt_path')
            else:
                b.set(x, 0, z, 'grass_block', snowy='false')
    for x in range(1, 12):
        for z in range(13):
            if (x == 11 or z in (0, 12)) and (x + z) % 5:
                b.set(x, 1, z, LEAVES)
    for x, z in ((1, 0), (1, 12), (11, 0), (11, 12)):
        b.lamp_post(x, 1, z)
    b.fill(6, 1, 6, 6, 3, 6, 'dark_oak_log', axis='y')
    b.set(6, 4, 6, 'shroomlight')
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) + abs(dz) <= 3:
                b.set(6 + dx, 5, 6 + dz, LEAVES)
            if abs(dx) + abs(dz) <= 1:
                b.set(6 + dx, 6, 6 + dz, LEAVES)
    for z in (5, 6, 7):
        b.stairs(9, 1, z, 'east')
    for x in (5, 6, 7):
        b.stairs(x, 1, 3, 'north')
        b.stairs(x, 1, 9, 'south')
    for x, z, flower in ((3, 2, 'poppy'), (3, 10, 'cornflower'), (9, 2, 'oxeye_daisy'), (9, 10, 'allium'), (2, 4, 'fern'), (2, 8, 'fern')):
        b.set(x, 1, z, flower)
    return b


OWN = {'plaza': plaza, 'garden_lamp': garden_lamp,
       'arm_hall': lambda: arm('yggdrasil:rootbank/trade_hall'),
       'arm_market': lambda: arm('yggdrasil:rootbank/market'),
       'arm_warehouse': lambda: arm('yggdrasil:rootbank/warehouse'),
       'arm_special': lambda: arm('yggdrasil:rootbank/special'),
       'cottage_small': cottage_small, 'cottage_family': cottage_family, 'cottage_tall': cottage_tall,
       'trade_hall': trade_hall, 'market': market, 'warehouse': warehouse, 'commons': commons}


def pad_reach():
    """Farthest corner any lot or the arm itself can reach from the plaza centre, as (along, across)."""
    along = max([ARM_START + ARM_LENGTH - 1] + [u + LIMITS[k][1] for u, _, k in LOTS] + [u + LIMITS[k][0] for u, _, k in LOTS])
    across = 1 + max(v[2] for v in LIMITS.values())
    return along, across


def check_lots():
    """No two lots of the pinwheel may overlap, with every building at its largest."""
    def boxes():
        for u, side, kind in LOTS:
            before, after, depth = LIMITS[kind]
            # Along the arm the building may be mirrored by its rotation, so take the wider reach both ways.
            half = max(before, after)
            if side == 'a':
                yield (u - half, u + half, -(1 + depth), -2)
            else:
                yield (u - half, u + half, 2, 1 + depth)

    arm_boxes = list(boxes()) + [(ARM_START, ARM_START + ARM_LENGTH - 1, -1, 1)]

    def turn(box, quarter):
        x0, x1, z0, z1 = box
        for _ in range(quarter):
            x0, x1, z0, z1 = z0, z1, -x1, -x0
        return x0, x1, z0, z1

    everything = [turn(box, q) for q in range(4) for box in arm_boxes]
    mid = PLAZA // 2
    everything.append((-mid, mid, -mid, mid))
    for i, a in enumerate(everything):
        for b in everything[i + 1:]:
            assert a[1] < b[0] or b[1] < a[0] or a[3] < b[2] or b[3] < a[2], ('lots overlap', a, b)
