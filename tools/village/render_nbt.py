"""Isometric render of vanilla village .nbt pieces, as vanilla and with the planned Rootbank block swaps.
usage: render_nbt.py out.png TILE piece[@rot] [piece ...]   (pieces side by side; style chosen per piece with a 'rb:' prefix)"""
import sys, os, random
sys.path.insert(0, os.path.dirname(__file__))
import nbt
from PIL import Image, ImageDraw

ROOT = sys.argv[1]
OUT, TILE = sys.argv[2], float(sys.argv[3])
SPECS = sys.argv[4:]

C = {
    'cobblestone': (122, 122, 122), 'mossy_cobblestone': (104, 124, 84), 'cobblestone_stairs': (122, 122, 122),
    'mossy_cobblestone_stairs': (104, 124, 84), 'cobblestone_wall': (122, 122, 122), 'mossy_cobblestone_wall': (104, 124, 84),
    'oak_stairs': (168, 136, 82), 'oak_planks': (174, 142, 86), 'oak_slab': (174, 142, 86), 'oak_log': (108, 86, 52),
    'dark_oak_log': (62, 44, 26), 'stripped_oak_log': (178, 146, 90), 'stripped_dark_oak_log': (96, 74, 46),
    'grass_block': (98, 156, 64), 'dirt': (124, 90, 60), 'dirt_path': (158, 128, 74), 'white_terracotta': (210, 178, 160),
    'glass_pane': (190, 222, 236), 'white_stained_glass_pane': (226, 230, 236), 'yellow_stained_glass_pane': (226, 210, 110),
    'water': (60, 110, 210), 'farmland': (100, 66, 40), 'wheat': (200, 186, 80), 'oak_door': (150, 116, 66),
    'oak_fence': (168, 136, 82), 'oak_fence_gate': (168, 136, 82), 'oak_leaves': (70, 120, 46), 'yggdrasil_leaves': (128, 176, 60),
    'smooth_stone_slab': (160, 160, 160), 'smooth_stone': (160, 160, 160), 'yellow_wool': (232, 200, 60),
    'white_wool': (236, 236, 236), 'hay_block': (196, 170, 60), 'bookshelf': (150, 110, 70), 'bell': (240, 200, 60),
    'white_bed': (236, 236, 236), 'yellow_bed': (232, 200, 60), 'chest': (160, 110, 50), 'torch': (255, 220, 120),
    'wall_torch': (255, 220, 120), 'lantern': (255, 200, 110), 'shroomlight': (250, 160, 70), 'dark_oak_fence': (62, 44, 26),
    'short_grass': (96, 150, 60), 'tall_grass': (96, 150, 60), 'dandelion': (240, 220, 60), 'poppy': (210, 40, 40),
    'ladder': (150, 116, 66), 'oak_trapdoor': (150, 116, 66), 'oak_pressure_plate': (174, 142, 86), 'clay': (160, 166, 178),
    'water_cauldron': (80, 80, 84), 'cauldron': (80, 80, 84), 'yellow_carpet': (232, 200, 60), 'white_carpet': (236, 236, 236),
    'composter': (120, 90, 50), 'barrel': (130, 96, 56), 'moss_carpet': (90, 120, 50), 'moss_block': (90, 120, 50),
}
SMALL = {'torch': .25, 'wall_torch': .25, 'lantern': .35, 'bell': .5, 'dandelion': .3, 'poppy': .3, 'short_grass': .45,
         'tall_grass': .45, 'oak_fence': .3, 'dark_oak_fence': .3, 'oak_fence_gate': .3, 'cobblestone_wall': .6,
         'mossy_cobblestone_wall': .6, 'ladder': .2, 'oak_pressure_plate': .9, 'wheat': .8}
FLAT = {'oak_slab': .5, 'smooth_stone_slab': .5, 'yellow_carpet': .08, 'white_carpet': .08, 'moss_carpet': .08,
        'oak_pressure_plate': .08, 'white_bed': .56, 'yellow_bed': .56, 'farmland': .94, 'dirt_path': .94}
PANE = {'glass_pane', 'white_stained_glass_pane', 'yellow_stained_glass_pane', 'oak_door', 'oak_trapdoor'}


def rootbank(name, props, x, y, z):
    """The planned processor: frames in dark oak (salvaged Yggdrasil wood), mossy foundations, Yggdrasil-leaf hedges."""
    rnd = random.Random(x * 73856093 ^ y * 19349663 ^ z * 83492791)
    swap = {'oak_log': 'dark_oak_log', 'stripped_oak_log': 'stripped_dark_oak_log', 'oak_leaves': 'yggdrasil_leaves',
            'oak_fence': 'oak_fence'}
    if name in swap: return swap[name]
    if name in ('cobblestone', 'cobblestone_stairs', 'cobblestone_wall') and rnd.random() < .3:
        return 'mossy_' + name
    if name == 'torch' and props.get('_post'):
        return 'shroomlight'
    return name


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def custom(kind):
    """Pieces that do not exist in vanilla, as planned for Rootbank."""
    b = []
    if kind == 'rootlamp':
        # Dark oak post on a mossy cobblestone foot, Shroomlight head under a dark oak slab cap
        b += [(1, 0, 1, 'mossy_cobblestone')]
        b += [(1, y, 1, 'dark_oak_fence') for y in (1, 2, 3)]
        b += [(1, 4, 1, 'shroomlight'), (1, 5, 1, 'oak_slab'), (0, 0, 1, 'moss_carpet'), (2, 0, 0, 'moss_carpet')]
        return (3, 6, 3), b
    if kind == 'dock':
        # Shore (z 0-2) and water (z 3-10); pier 3 wide runs out 7 blocks at water level + 1
        for x in range(9):
            for z in range(11):
                if z <= 2:
                    b.append((x, 0, z, 'grass_block'))
                else:
                    b.append((x, -1, z, 'dirt')); b.append((x, 0, z, 'water'))
        for z in range(2, 10):
            for x in (3, 4, 5):
                b.append((x, 1, z, 'oak_planks' if z > 2 else 'dirt_path'))
        for z in (4, 7, 9):
            for x in (3, 5):
                b.append((x, 0, z, 'dark_oak_log'))
        b += [(5, 2, 9, 'oak_fence'), (5, 3, 9, 'lantern'), (3, 2, 9, 'oak_fence'), (3, 2, 6, 'barrel'),
              (5, 2, 4, 'composter'), (6, 1, 8, 'oak_slab'), (7, 1, 8, 'oak_slab')]   # slabs: a moored boat
        b += [(1, 1, 1, 'oak_fence'), (1, 2, 1, 'lantern')]
        return (9, 4, 11), b
    raise ValueError(kind)


def piece(spec):
    if spec.startswith('custom:'):
        return custom(spec[7:])
    rb = spec.startswith('rb:')
    spec = spec[3:] if rb else spec
    size, bl, _ = nbt.blocks(os.path.join(ROOT, spec + '.nbt'))
    out = []
    for (x, y, z, name, props) in bl:
        n = name.split(':')[1]
        if rb: n = rootbank(n, props, x, y, z)
        out.append((x, y, z, n))
    return tuple(size), out


pieces = [piece(s) for s in SPECS]
W = int(sum((p[0][0] + p[0][2]) * TILE / 2 for p in pieces) + 60 * len(pieces))
H = int(max((p[0][0] + p[0][2]) * TILE / 4 + p[0][1] * TILE * .6 for p in pieces) + 80)
img = Image.new('RGB', (W, H))
d = ImageDraw.Draw(img)
for yy in range(H):
    t = yy / H
    d.line([(0, yy), (W, yy)], fill=(int(170 + 50 * t), int(205 + 35 * t), int(238 + 10 * t)))
ox = 30
for (sx, sy, sz), bl in pieces:
    bx = ox + sz * TILE / 2
    by = H - 40 - (sx + sz) * TILE / 4
    BH = TILE * .6

    def P(x, y, z):
        return (bx + (x - z) * TILE / 2, by + (x + z) * TILE / 4 - y * BH)

    def box(x0, y0, z0, x1, y1, z1, col):
        top = [P(x0, y1, z0), P(x1, y1, z0), P(x1, y1, z1), P(x0, y1, z1)]
        right = [P(x1, y1, z0), P(x1, y1, z1), P(x1, y0, z1), P(x1, y0, z0)]
        left = [P(x0, y1, z1), P(x1, y1, z1), P(x1, y0, z1), P(x0, y0, z1)]
        d.polygon(left, fill=shade(col, .72))
        d.polygon(right, fill=shade(col, .86))
        d.polygon(top, fill=col)

    # Ground plate under the piece
    for x in range(sx):
        for z in range(sz):
            box(x, -1, z, x + 1, 0, z + 1, (86, 140, 58))
    for (x, y, z, n) in sorted(bl, key=lambda b: (b[0] + b[2], b[1], b[0])):
        col = C.get(n, (150, 150, 150))
        if n in SMALL:
            s = SMALL[n]; m = (1 - s) / 2
            box(x + m, y, z + m, x + 1 - m, y + (1 if 'fence' in n or 'wall' in n or n in ('wheat', 'ladder') else s), z + 1 - m, col)
        elif n in FLAT:
            box(x, y, z, x + 1, y + FLAT[n], z + 1, col)
        elif n in PANE:
            box(x + .35, y, z + .35, x + .65, y + 1, z + .65, col)
        else:
            box(x, y, z, x + 1, y + 1, z + 1, col)
    ox += (sx + sz) * TILE / 2 + 60
img.save(OUT)
print(OUT, img.size)
