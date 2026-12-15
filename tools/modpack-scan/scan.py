"""Scan the mod jars of real modpacks for mixins that touch the same game methods as Yggdrasil Basin.

Reads jars only (zip entries as bytes); nothing is decompiled. A class counts when its bytes name the target class and
the target method, which is how a mixin records its target. Fabric jars use intermediary names, NeoForge jars Mojang
names. Usage: python scan.py <mods dir> <loader: neoforge|fabric> <out.json>
"""
import io, json, re, sys, zipfile, os

TARGETS = {
    # our hook: (owner, method) in Mojang names, then intermediary
    'ChunkGenerator.applyBiomeDecoration (DecorationMixin @Redirect Set.retainAll)': (
        ('net/minecraft/world/level/chunk/ChunkGenerator', 'applyBiomeDecoration'), ('net/minecraft/class_2794', 'method_12102')),
    'ChunkGenerator.tryGenerateStructure (StructureMixin @Redirect 1.21.1)': (
        ('net/minecraft/world/level/chunk/ChunkGenerator', 'tryGenerateStructure'), ('net/minecraft/class_2794', 'method_41044')),
    'NoiseBasedChunkGenerator.applyCarvers (TerrainMixin)': (
        ('net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator', 'applyCarvers'), ('net/minecraft/class_3754', 'method_12108')),
    'NoiseBasedChunkGenerator.getBaseHeight (BaseHeightMixin)': (
        ('net/minecraft/world/level/levelgen/NoiseBasedChunkGenerator', 'getBaseHeight'), ('net/minecraft/class_3754', 'method_16397')),
    'StructureCheck.canCreateStructure (StructureCheckMixin)': (
        ('net/minecraft/world/level/levelgen/structure/StructureCheck', 'canCreateStructure'), ('net/minecraft/class_6832', 'method_39829')),
    'Structure.generate': (
        ('net/minecraft/world/level/levelgen/structure/Structure', 'generate'), ('net/minecraft/class_3195', 'method_41614')),
    'WaterAnimal.checkSurfaceWaterAnimalSpawnRules (FishSpawnMixin)': (
        ('net/minecraft/world/entity/animal/WaterAnimal', 'checkSurfaceWaterAnimalSpawnRules'), ('net/minecraft/class_1480', 'method_38986')),
    'FireBlock.canBurn (Fabric fire mixin)': (
        ('net/minecraft/world/level/block/FireBlock', 'canBurn'), ('net/minecraft/class_2358', 'method_10195')),
}
ANNOT = ['Redirect', 'Inject', 'Overwrite', 'WrapOperation', 'WrapWithCondition', 'ModifyArg', 'ModifyArgs', 'ModifyVariable',
         'ModifyReturnValue', 'ModifyExpressionValue', 'ModifyConstant']
MIXIN = b'Lorg/spongepowered/asm/mixin/Mixin;'


def scan_zip(z, jar_name, loader, hits, depth=0):
    for info in z.infolist():
        n = info.filename
        if n.endswith('.jar') and depth < 2:
            try:
                with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                    scan_zip(inner, jar_name + '!' + n.rsplit('/', 1)[-1], loader, hits, depth + 1)
            except Exception:
                pass
            continue
        if not n.endswith('.class'):
            continue
        data = z.read(n)
        if MIXIN not in data:
            continue
        for label, (moj, inter) in TARGETS.items():
            for owner, method in (moj, inter):
                if owner.encode() in data and method.encode() in data:
                    kinds = [a for a in ANNOT if ('Lorg/spongepowered/asm/mixin/injection/%s;' % a).encode() in data
                             or ('Lcom/llamalad7/mixinextras/injector/%s;' % a).encode() in data
                             or ('Lcom/llamalad7/mixinextras/injector/wrapoperation/%s;' % a).encode() in data
                             or ('Lorg/spongepowered/asm/mixin/%s;' % a).encode() in data]
                    # what the class says right around the method name helps tell Set.retainAll apart
                    extra = []
                    if b'retainAll' in data:
                        extra.append('mentions Set.retainAll')
                    hits.append({'jar': jar_name, 'class': n, 'target': label, 'annotations': kinds, 'notes': extra})
                    break


def main():
    mods, loader, out = sys.argv[1], sys.argv[2], sys.argv[3]
    hits, jars = [], sorted(f for f in os.listdir(mods) if f.endswith('.jar'))
    for j in jars:
        try:
            with zipfile.ZipFile(os.path.join(mods, j)) as z:
                scan_zip(z, j, loader, hits)
        except Exception as e:
            hits.append({'jar': j, 'error': str(e)})
    json.dump({'mods': jars, 'hits': hits}, open(out, 'w', encoding='utf-8'), indent=1)
    by = {}
    for h in hits:
        if 'target' in h:
            by.setdefault(h['target'], []).append(h)
    print('%d jars' % len(jars))
    for t in TARGETS:
        print('\n##', t)
        for h in by.get(t, []):
            print('  %-60s %-28s %s %s' % (h['jar'][:60], ','.join(h['annotations']), h['class'].rsplit('/', 1)[-1], ' '.join(h['notes'])))


main()
