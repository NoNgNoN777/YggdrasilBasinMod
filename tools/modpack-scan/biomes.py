"""Which water biomes of a modpack does the basin rim mistake for land?

Reads biome definitions and biome tags from every jar of a pack (nested jars included) plus the loader jars, then
compares today's rule (BasinLayout.waterOf on the biome path) with a rule that also reads biome tags.
Usage: python biomes.py <instance dir>
"""
import io, json, os, re, sys, zipfile
from collections import defaultdict

inst = sys.argv[1]
biomes = set()
tags = defaultdict(set)          # tag id -> entries (biome ids or #tags)
struct_tags = defaultdict(set)


def read(z, name):
    for info in z.infolist():
        n = info.filename
        if n.endswith('.jar'):
            try:
                read(zipfile.ZipFile(io.BytesIO(z.read(n))), name + '!' + n)
            except Exception:
                pass
            continue
        m = re.match(r'data/([^/]+)/worldgen/biome/(.+)\.json$', n)
        if m:
            biomes.add(m.group(1) + ':' + m.group(2))
            continue
        m = re.match(r'data/([^/]+)/tags/(worldgen/biome|worldgen/structure)/(.+)\.json$', n)
        if m:
            try:
                j = json.loads(z.read(n).decode('utf-8', 'replace'))
            except Exception:
                continue
            vals = []
            for v in j.get('values', []):
                vals.append(v if isinstance(v, str) else v.get('id'))
            target = tags if m.group(2).endswith('biome') else struct_tags
            target[m.group(1) + ':' + m.group(3)].update(v for v in vals if v)


jars = [os.path.join(inst, 'mods', f) for f in os.listdir(os.path.join(inst, 'mods')) if f.endswith('.jar')]
for root, _, files in os.walk(os.path.join(inst, '..', '..', 'Install', 'libraries')) if False else []:
    pass
for j in jars:
    try:
        read(zipfile.ZipFile(j), os.path.basename(j))
    except Exception:
        pass
# datapacks shipped by the instance itself
for d in ('datapacks', 'global_packs', 'resourcepacks'):
    p = os.path.join(inst, d)
    if os.path.isdir(p):
        for f in os.listdir(p):
            if f.endswith('.zip'):
                try:
                    read(zipfile.ZipFile(os.path.join(p, f)), f)
                except Exception:
                    pass


def members(tag, seen=None):
    seen = seen or set()
    if tag in seen:
        return set()
    seen.add(tag)
    out = set()
    for v in tags.get(tag, ()):
        out |= members(v[1:], seen) if v.startswith('#') else {v}
    return out


def water_by_path(path):   # mirrors BasinLayout.waterOf
    if 'ocean' in path:
        return 2
    return 1 if any(k in path for k in ('beach', 'river', 'swamp', 'shore')) else 0


TAGS2 = ['minecraft:is_ocean', 'minecraft:is_deep_ocean']
TAGS1 = ['minecraft:is_beach', 'minecraft:is_river', 'c:is_swamp', 'c:is_beach', 'c:is_river', 'c:is_ocean', 'c:is_shallow_ocean']
sea = set().union(*(members(t) for t in TAGS2))
shore = set().union(*(members(t) for t in TAGS1))
print('biomes', len(biomes), 'modded', sum(1 for b in biomes if not b.startswith('minecraft:')))
print('tag sizes', {t: len(members(t)) for t in TAGS2 + TAGS1 + ['c:is_wet', 'c:is_wet/overworld']})
missed, changed_vanilla = [], []
for b in sorted(biomes | sea | shore):
    old = water_by_path(b.split(':', 1)[1])
    new = max(old, 2 if b in sea else 1 if b in shore else 0)
    if new != old:
        (changed_vanilla if b.startswith('minecraft:') else missed).append((b, old, new))
print('\nmodded biomes the path rule calls land but tags call water:', len(missed))
for b, o, n in missed:
    print('  ', b, o, '->', n)
print('\nvanilla biomes whose answer would change:', changed_vanilla)
wet = members('c:is_wet') | members('c:is_wet/overworld')
print('\nc:is_wet would add (not water by path):', sorted(b for b in wet if water_by_path(b.split(":", 1)[1]) == 0)[:40])
print('\nstructure tag eye_of_ender_located:', sorted(struct_tags.get('minecraft:eye_of_ender_located', [])))
print('structure tag village:', len(struct_tags.get('minecraft:village', [])))
