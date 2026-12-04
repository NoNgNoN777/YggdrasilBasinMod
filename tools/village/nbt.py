"""Minimal reader for Minecraft structure .nbt files (gzip, big-endian NBT)."""
import gzip, struct


def _read(buf, pos, tag):
    if tag == 1: return struct.unpack_from('>b', buf, pos)[0], pos + 1
    if tag == 2: return struct.unpack_from('>h', buf, pos)[0], pos + 2
    if tag == 3: return struct.unpack_from('>i', buf, pos)[0], pos + 4
    if tag == 4: return struct.unpack_from('>q', buf, pos)[0], pos + 8
    if tag == 5: return struct.unpack_from('>f', buf, pos)[0], pos + 4
    if tag == 6: return struct.unpack_from('>d', buf, pos)[0], pos + 8
    if tag == 7:
        n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
        return buf[pos:pos + n], pos + n
    if tag == 8:
        n = struct.unpack_from('>H', buf, pos)[0]; pos += 2
        return buf[pos:pos + n].decode('utf-8', 'replace'), pos + n
    if tag == 9:
        t = buf[pos]; n = struct.unpack_from('>i', buf, pos + 1)[0]; pos += 5
        out = []
        for _ in range(n):
            v, pos = _read(buf, pos, t); out.append(v)
        return out, pos
    if tag == 10:
        d = {}
        while True:
            t = buf[pos]; pos += 1
            if t == 0: return d, pos
            n = struct.unpack_from('>H', buf, pos)[0]; pos += 2
            name = buf[pos:pos + n].decode('utf-8', 'replace'); pos += n
            d[name], pos = _read(buf, pos, t)
    if tag == 11:
        n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
        return list(struct.unpack_from('>%di' % n, buf, pos)), pos + 4 * n
    if tag == 12:
        n = struct.unpack_from('>i', buf, pos)[0]; pos += 4
        return list(struct.unpack_from('>%dq' % n, buf, pos)), pos + 8 * n
    raise ValueError('tag %d' % tag)


def parse(buf):
    """The root compound of uncompressed NBT bytes."""
    t = buf[0]; n = struct.unpack_from('>H', buf, 1)[0]
    root, _ = _read(buf, 3 + n, t)
    return root


def load(path):
    return parse(gzip.open(path).read())


def blocks(path):
    """size (x,y,z), list of (x,y,z,name,props) for every block that is not air, and jigsaw targets."""
    r = load(path)
    pal = r.get('palette') or r['palettes'][0]
    names = [(p['Name'], p.get('Properties', {})) for p in pal]
    out, jig = [], []
    for b in r['blocks']:
        x, y, z = b['pos']
        name, props = names[b['state']]
        if name == 'minecraft:jigsaw':
            jig.append(b.get('nbt', {}).get('pool', ''))
            fs = b.get('nbt', {}).get('final_state', 'minecraft:air')
            name = fs.split('[')[0]
            props = {}
        if name in ('minecraft:air', 'minecraft:structure_void', 'minecraft:cave_air'):
            continue
        out.append((x, y, z, name, props))
    return tuple(r['size']), out, jig
