"""Generates the Rootbank village data from the vanilla 1.21.1 client jar:
template pools (copies of the Plains pools), processor lists and the root-lamp piece.

usage: python gen_data.py <path to 1.21.1.jar> <repo root>
"""
import gzip, io, json, os, struct, sys, zipfile

JAR, REPO = sys.argv[1], sys.argv[2]
DATA = os.path.join(REPO, 'src', 'main', 'resources', 'data', 'yggdrasil')
Z = zipfile.ZipFile(JAR)

POOLS = ['town_centers', 'houses', 'streets', 'decor', 'terminators', 'trees',
         'zombie/houses', 'zombie/streets', 'zombie/decor']
# Vanilla pool ids the village pieces ask for, redirected to our copies in this structure only.
ALIASES = ['streets', 'houses', 'decor', 'terminators', 'trees', 'zombie/streets', 'zombie/houses', 'zombie/decor']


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


def convert(element):
    kind = element['element_type']
    if kind in ('minecraft:legacy_single_pool_element', 'minecraft:single_pool_element'):
        element['processors'] = processor_list(element['processors'])
    elif kind == 'minecraft:list_pool_element':
        for e in element['elements']:
            convert(e)
    elif kind not in ('minecraft:feature_pool_element', 'minecraft:empty_pool_element'):
        raise SystemExit('unknown element type ' + kind)


for pool in POOLS:
    j = read('data/minecraft/worldgen/template_pool/village/plains/%s.json' % pool)
    for e in j['elements']:
        convert(e['element'])
    if j['fallback'].startswith('minecraft:village/plains/'):
        j['fallback'] = 'yggdrasil:rootbank/' + j['fallback'].split('village/plains/')[1]
    if pool == 'decor':
        lamps = [e for e in j['elements'] if e['element'].get('location') == 'minecraft:village/plains/plains_lamp_1']
        assert len(lamps) == 1 and lamps[0]['weight'] == 2
        lamps[0]['weight'] = 1
        j['elements'].insert(1, {'element': {'element_type': 'minecraft:legacy_single_pool_element',
                                             'location': 'yggdrasil:rootbank/root_lamp',
                                             'processors': {'processors': []}, 'projection': 'rigid'}, 'weight': 1})
    write('worldgen/template_pool/rootbank/%s.json' % pool, j)

for name, body in sorted(LISTS.items()):
    write('worldgen/processor_list/rootbank/%s.json' % name, body)

write('worldgen/structure/rootbank_village.json', {
    'type': 'minecraft:jigsaw', 'biomes': '#yggdrasil:has_structure/rootbank_village',
    'max_distance_from_center': 64, 'pool_aliases': [
        {'type': 'minecraft:direct', 'alias': 'minecraft:village/plains/' + a, 'target': 'yggdrasil:rootbank/' + a}
        for a in ALIASES],
    'project_start_to_heightmap': 'WORLD_SURFACE_WG', 'size': 5, 'spawn_overrides': {},
    'start_height': {'absolute': 0}, 'start_pool': 'yggdrasil:rootbank/town_centers',
    'step': 'surface_structures', 'terrain_adaptation': 'none', 'use_expansion_hack': True})


# ---------------------------------------------------------------- the root lamp piece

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


def root_lamp():
    """Mossy cobblestone foot (the jigsaw), three dark oak fences, a Shroomlight head and a dark oak slab cap."""
    palette = [
        {'Name': 'minecraft:jigsaw', 'Properties': {'orientation': 'down_south'}},
        {'Name': 'minecraft:dark_oak_fence', 'Properties': {'east': 'false', 'north': 'false', 'south': 'false', 'waterlogged': 'false', 'west': 'false'}},
        {'Name': 'minecraft:shroomlight'},
        {'Name': 'minecraft:dark_oak_slab', 'Properties': {'type': 'bottom', 'waterlogged': 'false'}},
        {'Name': 'minecraft:moss_carpet'},
    ]
    blocks = [{'pos': [1, 0, 1], 'state': 0, 'nbt': {
        'name': 'minecraft:bottom', 'target': 'minecraft:bottom', 'pool': 'minecraft:empty',
        'final_state': 'minecraft:mossy_cobblestone', 'joint': 'rollable', 'id': 'minecraft:jigsaw'}}]
    blocks += [{'pos': [1, y, 1], 'state': 1} for y in (1, 2, 3)]
    blocks += [{'pos': [1, 4, 1], 'state': 2}, {'pos': [1, 5, 1], 'state': 3},
               {'pos': [0, 0, 1], 'state': 4}, {'pos': [2, 0, 0], 'state': 4}]
    root = {'DataVersion': 3955, 'size': [3, 6, 3], 'palette': palette, 'blocks': blocks, 'entities': []}
    _, body = payload(root)
    p = os.path.join(DATA, 'structure', 'rootbank', 'root_lamp.nbt')
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'wb') as f:
        f.write(gzip.compress(b'\x0a' + utf('') + body, mtime=0))


root_lamp()
print('pools', len(POOLS), 'processor lists', sorted(LISTS), 'aliases', len(ALIASES))
