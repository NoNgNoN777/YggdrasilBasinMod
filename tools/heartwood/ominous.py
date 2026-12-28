#!/usr/bin/env python3
"""Sets the ominous mode of the four Heartwood trial spawners.

The templates keep their normal mode. Ominous mode gets more and better-armed mobs and ejects its own reward table,
which always holds a root key. Running the script again writes the same bytes. Run from the repository root:

    python tools/heartwood/ominous.py
"""
import gzip
import io
import pathlib
import struct

ROOT = pathlib.Path(__file__).resolve().parents[2]
TEMPLATES = ROOT / 'src/main/resources/data/yggdrasil/structure/heartwood'
REWARD = 'yggdrasil:spawners/heartwood/reward_ominous'
BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTES, STRING, LIST, COMPOUND, INTS, LONGS = range(1, 13)
SCALARS = {BYTE: 'b', SHORT: 'h', INT: 'i', LONG: 'q', FLOAT: 'f', DOUBLE: 'd'}

# total mobs, extra per extra player, at once, extra at once per player, then (weight, mob, equipment)
ROOMS = {
    'dry': (8, 3, 3, 1, [(2, 'spider', None), (1, 'cave_spider', None)]),
    'sap': (9, 3, 3, 1, [(2, 'zombie', 'melee'), (1, 'skeleton', 'ranged')]),
    'subroot': (9, 3, 4, 1, [(2, 'bogged', 'ranged'), (1, 'slime', None)]),
    'vault': (7, 2, 3, 1, [(1, 'bogged', 'ranged')]),
}


def read(stream, kind):
    def unpack(code):
        return struct.unpack('>' + code, stream.read(struct.calcsize(code)))[0]

    def text():
        return stream.read(unpack('H')).decode('utf-8')

    if kind in SCALARS:
        return unpack(SCALARS[kind])
    if kind == BYTES:
        return stream.read(unpack('i'))
    if kind == STRING:
        return text()
    if kind == LIST:
        element = unpack('b')
        return element, [read(stream, element) for _ in range(unpack('i'))]
    if kind == COMPOUND:
        out = {}
        while True:
            child = unpack('b')
            if child == 0:
                return out
            name = text()
            out[name] = (child, read(stream, child))
    return [unpack('i' if kind == INTS else 'q') for _ in range(unpack('i'))]


def write(out, kind, value):
    def pack(code, item):
        out.write(struct.pack('>' + code, item))

    def text(item):
        raw = item.encode('utf-8')
        pack('H', len(raw))
        out.write(raw)

    if kind in SCALARS:
        pack(SCALARS[kind], value)
    elif kind == BYTES:
        pack('i', len(value))
        out.write(value)
    elif kind == STRING:
        text(value)
    elif kind == LIST:
        pack('b', value[0])
        pack('i', len(value[1]))
        for item in value[1]:
            write(out, value[0], item)
    elif kind == COMPOUND:
        for name, (child, item) in value.items():
            pack('b', child)
            text(name)
            write(out, child, item)
        pack('b', 0)
    else:
        pack('i', len(value))
        for item in value:
            pack('i' if kind == INTS else 'q', item)


def compound(**children):
    return (COMPOUND, dict(children))


def potential(weight, mob, equipment):
    data = {'entity': compound(id=(STRING, 'minecraft:' + mob))}
    if equipment:
        data['equipment'] = compound(loot_table=(STRING, 'minecraft:equipment/trial_chamber_' + equipment),
                                     slot_drop_chances=(FLOAT, 0.0))
    return {'weight': (INT, weight), 'data': (COMPOUND, data)}


def ominous(room, normal):
    total, total_each, together, together_each, mobs = ROOMS[room]
    config = dict(normal)
    for name, value in (('total_mobs', total), ('total_mobs_added_per_player', total_each),
                        ('simultaneous_mobs', together), ('simultaneous_mobs_added_per_player', together_each)):
        config[name] = (normal[name][0], float(value))
    config['spawn_potentials'] = (LIST, (COMPOUND, [potential(*mob) for mob in mobs]))
    config['loot_tables_to_eject'] = (LIST, (COMPOUND, [{'weight': (INT, 1), 'data': (STRING, REWARD)}]))
    return (COMPOUND, config)


def main():
    for room in ROOMS:
        path = TEMPLATES / f'spawner_{room}.nbt'
        raw = path.read_bytes()
        zipped = raw[:2] == b'\x1f\x8b'
        stream = io.BytesIO(gzip.decompress(raw) if zipped else raw)
        kind = stream.read(1)[0]
        name = stream.read(struct.unpack('>H', stream.read(2))[0])
        root = read(stream, kind)
        entity = root['blocks'][1][1][0]['nbt'][1]
        entity['ominous_config'] = ominous(room, entity['normal_config'][1])
        out = io.BytesIO()
        out.write(bytes([kind]) + struct.pack('>H', len(name)) + name)
        write(out, kind, root)
        data = out.getvalue()
        path.write_bytes(gzip.compress(data, mtime=0) if zipped else data)
        print(path.relative_to(ROOT), 'ominous:', ROOMS[room][0], 'mobs')


if __name__ == '__main__':
    main()
