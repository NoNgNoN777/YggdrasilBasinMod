"""Generates the Rootbank village data: the town's own templates (templates.py), the jigsaw pools that fill its lots,
processor lists built from the vanilla 1.21.1 client jar, and the structure.

The town is written twice: the 0.9.4 style (templates.py, "rootbank") for worlds born before 1.3, and the 1.3 style
(reborn.py, "rootbank2") for newer ones. One structure set offers both; the mod keeps the one the world was born with.

usage: python gen_data.py <path to 1.21.1.jar> <repo root>
"""
import gzip, io, json, os, shutil, struct, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbt, reborn, rewards, templates

JAR, REPO = sys.argv[1], sys.argv[2]
DATA = os.path.join(REPO, 'src', 'main', 'resources', 'data', 'yggdrasil')
Z = zipfile.ZipFile(JAR)

# Pool elements: (template, weight). Vanilla houses are named without a namespace. Plains small house 5 is left out:
# it spawns two villagers for its one bed and asks the decor pool for lamps.
CIVIC = {'trade_hall': [('own:trade_hall', 1)], 'market': [('own:market', 1)], 'warehouse': [('own:warehouse', 1)],
         'special': [('own:manor', 1), ('own:archive', 1)]}
DWELLINGS = [('own:cottage_small', 4), ('own:cottage_family', 4), ('own:cottage_tall', 4)] + \
            [('plains_small_house_%d' % i, 1) for i in (1, 2, 3, 4, 6, 7, 8)] + [('plains_big_house_1', 1)]
# The mixed lot: another home, a farm or a vanilla workshop.
MIXED = [('own:cottage_small', 3), ('own:cottage_family', 3), ('plains_small_farm_1', 6),
         ('plains_cartographer_1', 2), ('plains_temple_3', 2), ('plains_masons_house_1', 2)]


def read(path):
    return json.loads(Z.read(path).decode('utf-8'))


def write(rel, obj):
    p = os.path.join(DATA, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with io.open(p, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def swap(src, dst, chance):
    return {'from': src, 'to': dst, 'chance': round(chance, 4)}


def rootbank_step(cobble_chance, stone=True):
    """Dark oak frames and Yggdrasil leaves always; mossy stone up to a final share of 30%."""
    swaps = [swap('minecraft:oak_log', 'minecraft:dark_oak_log', 1),
             swap('minecraft:oak_wood', 'minecraft:dark_oak_wood', 1),
             swap('minecraft:stripped_oak_log', 'minecraft:stripped_dark_oak_log', 1),
             swap('minecraft:stripped_oak_wood', 'minecraft:stripped_dark_oak_wood', 1),
             swap('minecraft:oak_leaves', 'yggdrasil:yggdrasil_leaves', 1)]
    if stone:
        if cobble_chance > 0:
            swaps.append(swap('minecraft:cobblestone', 'minecraft:mossy_cobblestone', cobble_chance))
        swaps.append(swap('minecraft:cobblestone_stairs', 'minecraft:mossy_cobblestone_stairs', .3))
        swaps.append(swap('minecraft:cobblestone_wall', 'minecraft:mossy_cobblestone_wall', .3))
    return {'processor_type': 'yggdrasil:swap_blocks', 'swaps': swaps}


def top_up(already):
    """Chance that turns a share `already` of mossy cobblestone into a final 30%."""
    return max(0.0, (.3 - already) / (1 - already))


LISTS = {}


def processor_list(vanilla):
    """The id of our list: the vanilla processors of this piece, then the Rootbank step."""
    if isinstance(vanilla, str):
        name = vanilla.split(':')[1]
        procs = read('data/minecraft/worldgen/processor_list/%s.json' % name)['processors']
    else:
        name = 'plain'
        procs = vanilla['processors']
        if procs:
            raise SystemExit('unexpected inline processors: %r' % procs)
    if name == 'zombie_plains':
        step = rootbank_step(0, stone=False)
    else:
        share = {'mossify_10_percent': .1, 'mossify_20_percent': .2, 'mossify_70_percent': .7}.get(name, 0)
        step = rootbank_step(top_up(share))
    LISTS[name] = {'processors': procs + [step]}
    return 'yggdrasil:rootbank/' + name


# ---------------------------------------------------------------- structure files

def utf(s):
    b = s.encode('utf-8')
    return struct.pack('>H', len(b)) + b


def payload(v):
    """(tag, bytes) for an int, str, dict or list (lists of ints are written as TAG_List of TAG_Int)."""
    if isinstance(v, int):
        return 3, struct.pack('>i', v)
    if isinstance(v, str):
        return 8, utf(v)
    if isinstance(v, dict):
        out = b''
        for k, x in v.items():
            t, b = payload(x)
            out += bytes([t]) + utf(k) + b
        return 10, out + b'\x00'
    if isinstance(v, list):
        items = [payload(x) for x in v]
        t = items[0][0] if items else 0
        return 9, bytes([t]) + struct.pack('>i', len(items)) + b''.join(b for _, b in items)
    raise TypeError(v)


def structure_file(name, root):
    _, body = payload(root)
    p = os.path.join(DATA, 'structure', FOLDER, name + '.nbt')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'wb') as f:
        f.write(gzip.compress(b'\x0a' + utf('') + body, mtime=0))


def vanilla_extent(name):
    """(blocks before the entrance, blocks after it, depth) of a vanilla house entered from its west side."""
    buf = gzip.decompress(Z.read('data/minecraft/structure/village/plains/houses/%s.nbt' % name))
    root = nbt.parse(buf)
    pal = root.get('palette') or root['palettes'][0]
    doors = [(b['pos'], pal[b['state']]['Properties']['orientation']) for b in root['blocks']
             if pal[b['state']]['Name'] == 'minecraft:jigsaw' and b['nbt']['name'] == 'minecraft:building_entrance']
    assert len(doors) == 1 and doors[0][1] == 'west_up' and doors[0][0][0] == 0, (name, doors)
    z = doors[0][0][2]
    return z, root['size'][2] - 1 - z, root['size'][0]


def own_extent(name):
    b = OWN[name]()
    doors = [pos for pos, c in b.cells.items() if c[0] == 'minecraft:jigsaw' and c[2]['name'] == 'minecraft:building_entrance']
    assert len(doors) == 1 and doors[0][0] == 0, (name, doors)
    return doors[0][2], b.size[2] - 1 - doors[0][2], b.size[0]


VANILLA_LISTS = None


def element(template, kind):
    """A pool element for template, after checking that it fits a lot of this kind."""
    own = template.startswith('own:')
    name = template[4:] if own else template
    extent = own_extent(name) if own else vanilla_extent(name)
    assert all(e <= m for e, m in zip(extent, templates.LIMITS[kind])), (template, extent, 'does not fit', kind)
    if own:
        return {'element_type': 'minecraft:single_pool_element', 'location': 'yggdrasil:%s/%s' % (FOLDER, name),
                'processors': processor_list('minecraft:mossify_20_percent'), 'projection': 'rigid'}
    location = 'minecraft:village/plains/houses/' + name
    pool = read('data/minecraft/worldgen/template_pool/village/plains/houses.json')
    source = next(e['element'] for e in pool['elements'] if e['element'].get('location') == location)
    return {'element_type': source['element_type'], 'location': location,
            'processors': processor_list(source['processors']), 'projection': 'rigid'}


def pool(name, elements):
    write('worldgen/template_pool/%s/%s.json' % (FOLDER, name), {'elements': elements, 'fallback': 'minecraft:empty'})


WATERFRONT = [('own:boatyard', 1), ('own:net_rack', 1), ('own:cargo_yard', 1), ('own:signal_tower', 1)]


def single(name):
    return {'weight': 1, 'element': {'element_type': 'minecraft:single_pool_element', 'location': 'yggdrasil:%s/%s' % (FOLDER, name),
                                     'processors': {'processors': []}, 'projection': 'rigid'}}


def town(dwellings, mixed):
    """Templates and pools of the style in FOLDER/OWN; returns how many templates were written."""
    # Streets: the plaza and its four arms, written as they are (no processors: the bell and lamps stay put).
    for name in ('plaza', 'arm_hall', 'arm_market', 'arm_warehouse', 'arm_special'):
        structure_file(name, OWN[name]().tree())
        pool('town_centers' if name == 'plaza' else name, [{'weight': 1, 'element': {
            'element_type': 'minecraft:single_pool_element', 'location': 'yggdrasil:%s/%s' % (FOLDER, name),
            'processors': {'processors': []}, 'projection': 'rigid'}}])

    # The craft and port towns: one plaza per trade, each naming its own four arms, so a town has a single trade.
    district = []
    for size in ('craft', 'port'):
        for trade in templates.TRADES:
            plaza = 'plaza_%s_%s' % (size, trade)
            structure_file(plaza, OWN[plaza]().tree())
            district.append(plaza)
            for arm in templates.ARMS:
                name = 'arm_%s_%s_%s' % (size, trade, arm)
                structure_file(name, OWN[name]().tree())
                district.append(name)
                pool('%s_%s/arm_%s' % (size, trade, arm), [single(name)])
        pool('town_centers_' + size, [single('plaza_%s_%s' % (size, trade)) for trade in templates.TRADES])
    for trade in templates.TRADES:
        pool('workshop_' + trade, [{'weight': 1, 'element': element('own:workshop_' + trade, 'workshop')}])
    pool('waterfront', [{'weight': w, 'element': element(t, 'waterfront')} for t, w in WATERFRONT])

    own = {t[4:] for choices in list(CIVIC.values()) + [dwellings, mixed, WATERFRONT] for t, _ in choices if t.startswith('own:')}
    own |= {'workshop_' + trade for trade in templates.TRADES}
    for name in sorted(own):
        structure_file(name, OWN[name]().tree())
    for name, choices in CIVIC.items():
        pool(name, [{'weight': w, 'element': element(t, 'civic')} for t, w in choices])
    pool('dwellings', [{'weight': w, 'element': element(t, 'dwelling')} for t, w in dwellings])
    pool('mixed', [{'weight': w, 'element': element(t, 'mixed')} for t, w in mixed])
    return len(own) + 5 + len(district)


for _size in templates.LAYOUTS:
    templates.check_lots(_size)
for sub in ('worldgen/template_pool/rootbank', 'worldgen/processor_list/rootbank', 'structure/rootbank',
            'worldgen/template_pool/rootbank2', 'structure/rootbank2'):
    shutil.rmtree(os.path.join(DATA, sub), ignore_errors=True)

FOLDER, OWN = 'rootbank', templates.OWN
templates_written = town(DWELLINGS, MIXED)
FOLDER, OWN = 'rootbank2', reborn.OWN
templates_written += town([('own:' + n, w) for n, w in reborn.DWELLINGS], [('own:' + n, w) for n, w in reborn.MIXED])

# Rewards: loot tables and the text of the banner and books.
for name, pools in rewards.tables().items():
    write('loot_table/chests/rootbank/%s.json' % name, {'type': 'minecraft:chest', 'pools': pools,
                                                       'random_sequence': rewards.NAME + name})
for index, code in enumerate(('en_us', 'th_th')):
    path = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'yggdrasil', 'lang', code + '.json')
    with io.open(path, encoding='utf-8') as f:
        entries = json.load(f)
    entries.update(rewards.lang(index))
    with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(entries, f, ensure_ascii=False, indent=2)
        f.write('\n')

for name, body in sorted(LISTS.items()):
    write('worldgen/processor_list/rootbank/%s.json' % name, body)

# One structure per town size (VillageSite.Size). The structure set offers all three at the planned chunk and the mod
# keeps only the size the basin planned; max_distance_from_center bounds the jigsaw and must cover the size's reach.
STRUCTURES = {'rootbank_village': ('town_centers', 64, 'market'), 'rootbank_town': ('town_centers_craft', 80, 'craft'),
              'rootbank_port': ('town_centers_port', 96, 'port')}
ids = []
for folder, prefix in (('rootbank', 'rootbank_'), ('rootbank2', 'rootbank2_')):
  for name, (start, reach, size) in STRUCTURES.items():
    name = prefix + name[len('rootbank_'):]
    ids.append('yggdrasil:' + name)
    along, across = templates.pad_reach(size)
    assert along < reach and across < reach, (name, along, reach)
    write('worldgen/structure/%s.json' % name, {
        'type': 'minecraft:jigsaw', 'biomes': '#yggdrasil:has_structure/rootbank_village',
        'max_distance_from_center': reach, 'project_start_to_heightmap': 'WORLD_SURFACE_WG', 'size': 6,
        'spawn_overrides': {}, 'start_height': {'absolute': 0}, 'start_jigsaw_name': 'yggdrasil:center',
        'start_pool': 'yggdrasil:%s/%s' % (folder, start), 'step': 'surface_structures', 'terrain_adaptation': 'none',
        'use_expansion_hack': False})
NL = chr(10)
with io.open(os.path.join(DATA, 'worldgen', 'structure_set', 'rootbank_villages.json'), 'w', encoding='utf-8', newline=NL) as f:
    f.write('{' + NL + '  "placement": { "type": "yggdrasil:basin_village" },' + NL + '  "structures": [' + NL
            + (',' + NL).join('    { "structure": "%s", "weight": 1 }' % i for i in ids) + NL + '  ]' + NL + '}' + NL)
write('tags/worldgen/structure/rootbank.json', {'replace': False, 'values': ids})
vanilla = os.path.join(REPO, 'src', 'main', 'resources', 'data', 'minecraft', 'tags', 'worldgen', 'structure', 'village.json')
with io.open(vanilla, 'w', encoding='utf-8', newline=NL) as f:
    json.dump({'replace': False, 'values': ids}, f, indent=2)
    f.write(NL)
print('loot tables', len(rewards.tables()), 'templates', templates_written, 'processor lists', sorted(LISTS),
      'reach', {size: templates.pad_reach(size) for size in templates.LAYOUTS})
