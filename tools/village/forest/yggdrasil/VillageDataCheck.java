package forest.yggdrasil;

import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.datafix.DataFixers;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.storage.LevelStorageSource;

/**
 * Offline check of the village data and the real jigsaw assembly, without launching the game: loads the vanilla and mod
 * data through the game's own codecs, then asks the Rootbank structure to generate on village basins of one seed with
 * the real biome source, answering base height through the mod's own Worldgen.baseHeight.
 *
 * Needs the NeoForge 21.1.268 server libraries on the classpath. args: seed villages repoRoot
 */
public class VillageDataCheck {
    static int failures;

    static void check(boolean ok, String what) {
        if (!ok) {
            failures++;
            System.out.println("FAIL " + what);
        }
    }

    /** The noise generator is final, so the base-height hook is reproduced by delegating and calling the mod's method. */
    static final class RidgeHeights extends ChunkGenerator {
        private final NoiseBasedChunkGenerator noise;
        RidgeHeights(NoiseBasedChunkGenerator noise) { super(noise.getBiomeSource()); this.noise = noise; }
        @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
            return Worldgen.baseHeight(this, x, z, noise.getBaseHeight(x, z, type, level, random));
        }
        @Override protected com.mojang.serialization.MapCodec<? extends ChunkGenerator> codec() { throw new UnsupportedOperationException(); }
        @Override public void applyCarvers(WorldGenRegion r, long s, RandomState st, BiomeManager b, StructureManager m, ChunkAccess c, GenerationStep.Carving g) {}
        @Override public void buildSurface(WorldGenRegion r, StructureManager m, RandomState st, ChunkAccess c) {}
        @Override public void spawnOriginalMobs(WorldGenRegion r) {}
        @Override public int getGenDepth() { return noise.getGenDepth(); }
        @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender b, RandomState st, StructureManager m, ChunkAccess c) { throw new UnsupportedOperationException(); }
        @Override public int getSeaLevel() { return noise.getSeaLevel(); }
        @Override public int getMinY() { return noise.getMinY(); }
        @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) { return noise.getBaseColumn(x, z, level, random); }
        @Override public void addDebugScreenInfo(List<String> out, RandomState random, BlockPos pos) {}
    }

    /** Generates every stronghold of the seed's rings that comes near a basin, sinks it, and checks the result. */
    static void strongholds(RegistryAccess access, NoiseBasedChunkGenerator noise, BiomeSource source, RandomState random,
                            StructureTemplateManager templates, LevelHeightAccessor heights, long seed) {
        var structure = access.registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.withDefaultNamespace("stronghold"));
        var set = access.registryOrThrow(Registries.STRUCTURE_SET).get(ResourceLocation.withDefaultNamespace("strongholds"));
        var state = noise.createState(access.lookupOrThrow(Registries.STRUCTURE_SET), random, seed);
        var ring = state.getRingPositionsFor((net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement) set.placement());
        Worldgen.overworld = noise;
        var column = new Terrain.Column();
        int total = 0, touched = 0, capped = 0, roots = 0, maxDrop = 0, worstLeft = 0, lowest = 999;
        for (ChunkPos pos : ring) {
            Basin basin = Basin.at(seed, pos.getMiddleBlockX(), pos.getMiddleBlockZ());
            if (!basin.reaches(pos.getMiddleBlockX(), pos.getMiddleBlockZ(), 200)) continue;
            StructureStart start = structure.generate(access, noise, source, random, templates, seed, pos, 0, heights, h -> true);
            if (!start.isValid()) continue;
            total++;
            int before = 0, top = -999;
            for (var p : start.getPieces()) before = Math.max(before, Worldgen.exposure(seed, p.getBoundingBox(), 63, column));
            if (before == 0) continue;
            touched++;
            int y0 = start.getPieces().get(0).getBoundingBox().minY();
            Worldgen.sinkStronghold(noise, seed, structure, start);
            int drop = y0 - start.getPieces().get(0).getBoundingBox().minY();
            int left = 0, min = 999, portal = 0;
            net.minecraft.world.level.levelgen.structure.BoundingBox room = null;
            for (var p : start.getPieces()) {
                left = Math.max(left, Worldgen.exposure(seed, p.getBoundingBox(), 63, column));
                min = Math.min(min, p.getBoundingBox().minY());
                if (p instanceof net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces.PortalRoom) { room = p.getBoundingBox(); portal++; }
            }
            check(start.getBoundingBox().minY() <= min && start.getBoundingBox().minY() >= min - 12, "cached box follows the move");
            check(portal == 1, "portal room present");
            check(min >= Worldgen.STRONGHOLD_FLOOR, "lowest piece " + min);
            check(left == 0 || min == Worldgen.STRONGHOLD_FLOOR, "still exposed by " + left + " with room to sink, at " + pos);
            if (left > 0) capped++;
            maxDrop = Math.max(maxDrop, drop);
            worstLeft = Math.max(worstLeft, left);
            lowest = Math.min(lowest, min);
            TreeShape tree = basin.layout(seed).tree();
            if (room != null) {
                boolean hit = false;
                for (var l : tree.limbs)
                    if (l.maxX() >= room.minX() && l.minX() <= room.maxX() && l.maxZ() >= room.minZ() && l.minZ() <= room.maxZ()
                        && l.maxY() >= room.minY() && l.minY() <= room.maxY()) hit = true;
                if (hit) roots++;
            }
            System.out.printf(Locale.ROOT, "stronghold chunk %d,%d (block %d,%d): sank %d, left exposed %d, lowest %d, portal room y %d..%d%n",
                pos.x, pos.z, pos.getMinBlockX(), pos.getMinBlockZ(), drop, left, min, room == null ? 0 : room.minY(), room == null ? 0 : room.maxY());
        }
        System.out.println("strongholds near basins " + total + ", under dug ground " + touched + ", max sink " + maxDrop
            + ", still exposed " + capped + " (worst " + worstLeft + "), lowest piece " + (touched == 0 ? "-" : lowest) + ", portal rooms in root boxes " + roots);
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        int wanted = Integer.parseInt(a[1]);
        Path repo = Path.of(a[2]);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        // Register what the mod registers, as the mod bus would.
        for (Registry<?> r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.STRUCTURE_PLACEMENT, BuiltInRegistries.STRUCTURE_PROCESSOR))
            ((MappedRegistry<?>) r).unfreeze();
        Block leaves = Registry.register(BuiltInRegistries.BLOCK, ResourceLocation.fromNamespaceAndPath("yggdrasil", "yggdrasil_leaves"),
            new SunLeaves(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES)));
        Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, ResourceLocation.fromNamespaceAndPath("yggdrasil", "basin_village"),
            (StructurePlacementType<BasinVillagePlacement>) () -> BasinVillagePlacement.CODEC);
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, ResourceLocation.fromNamespaceAndPath("yggdrasil", "swap_blocks"),
            (StructureProcessorType<SwapBlockProcessor>) () -> SwapBlockProcessor.CODEC);

        var vanilla = ServerPacksSource.createVanillaPackSource();
        var mod = new PathPackResources(new PackLocationInfo("yggdrasil", Component.literal("yggdrasil"), PackSource.BUILT_IN, Optional.empty()),
            repo.resolve("src/main/resources"));
        var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(vanilla, mod));
        RegistryAccess.Frozen builtIn = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        RegistryAccess.Frozen world = RegistryDataLoader.load(resources, builtIn, RegistryDataLoader.WORLDGEN_REGISTRIES);
        RegistryAccess.Frozen access = new RegistryAccess.ImmutableRegistryAccess(
            Stream.concat(builtIn.registries(), world.registries()).map(RegistryAccess.RegistryEntry::value).toList()).freeze();
        // Biome tags, bound as a server reload binds them, so the structure's biome filter is the real one.
        var biomeReg = access.registryOrThrow(Registries.BIOME);
        var biomeTags = new java.util.HashMap<net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome>,
            List<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>>();
        new net.minecraft.tags.TagLoader<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>(
            id -> biomeReg.getHolder(ResourceKey.create(Registries.BIOME, id)), "tags/worldgen/biome").loadAndBuild(resources)
            .forEach((id, list) -> biomeTags.put(net.minecraft.tags.TagKey.create(Registries.BIOME, id), List.copyOf(list)));
        biomeReg.bindTags(biomeTags);
        var structures = access.registryOrThrow(Registries.STRUCTURE);
        Structure village = structures.get(ResourceLocation.fromNamespaceAndPath("yggdrasil", "rootbank_village"));
        check(village != null, "structure loaded");
        check(village.biomes().size() > 50 && village.biomes().contains(biomeReg.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS))
            && !village.biomes().contains(biomeReg.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.NETHER_WASTES)),
            "village biome tag is the Overworld, " + village.biomes().size() + " biomes");
        var sets = access.registryOrThrow(Registries.STRUCTURE_SET);
        var set = sets.get(ResourceLocation.fromNamespaceAndPath("yggdrasil", "rootbank_villages"));
        check(set != null && set.placement() instanceof BasinVillagePlacement, "structure set uses the basin placement");
        System.out.println("data loaded: " + access.registryOrThrow(Registries.TEMPLATE_POOL).keySet().stream()
            .filter(k -> k.getNamespace().equals("yggdrasil")).count() + " mod pools");

        // Block swap keeps properties.
        var swap = new SwapBlockProcessor(List.of(new SwapBlockProcessor.Swap(Blocks.OAK_LOG, Blocks.DARK_OAK_LOG, 1),
            new SwapBlockProcessor.Swap(Blocks.OAK_LEAVES, leaves, 1),
            new SwapBlockProcessor.Swap(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, .3F)));
        BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        var info = new StructureTemplate.StructureBlockInfo(new BlockPos(3, 4, 5), log, null);
        BlockState out = swap.processBlock(null, BlockPos.ZERO, BlockPos.ZERO, info, info, null).state();
        check(out.is(Blocks.DARK_OAK_LOG) && out.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X, "log axis kept");
        int mossy = 0;
        for (int i = 0; i < 20000; i++) {
            var c = new StructureTemplate.StructureBlockInfo(new BlockPos(i * 7, i % 60, i * 13), Blocks.COBBLESTONE.defaultBlockState(), null);
            if (swap.processBlock(null, BlockPos.ZERO, BlockPos.ZERO, c, c, null).state().is(Blocks.MOSSY_COBBLESTONE)) mossy++;
        }
        check(Math.abs(mossy / 20000.0 - .3) < .02, "30% mossy, got " + mossy / 20000.0);

        // The root lamp parses as a structure template.
        var lampTag = net.minecraft.nbt.NbtIo.readCompressed(repo.resolve("src/main/resources/data/yggdrasil/structure/rootbank/root_lamp.nbt"),
            net.minecraft.nbt.NbtAccounter.unlimitedHeap());
        var lamp = new StructureTemplate();
        lamp.load(BuiltInRegistries.BLOCK.asLookup(), lampTag);
        check(lamp.getSize().getY() == 6, "lamp size");

        // Real jigsaw assembly on village basins.
        var presets = access.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
        var source = MultiNoiseBiomeSource.createFromPreset(presets.getHolderOrThrow(ResourceKey.create(
            Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST, ResourceLocation.withDefaultNamespace("overworld"))));
        var settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var noise = new NoiseBasedChunkGenerator(source, settings);
        var generator = new RidgeHeights(noise);
        var random = RandomState.create(settings.value(), access.lookupOrThrow(Registries.NOISE), seed);
        Worldgen.overworld = generator;
        Worldgen.overworldSeed = seed;
        BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));
        var storage = LevelStorageSource.createDefault(Files.createTempDirectory("yggcheck")).createAccess("w");
        var templates = new StructureTemplateManager(resources, storage, DataFixers.getDataFixer(), BuiltInRegistries.BLOCK.asLookup());
        var heights = LevelHeightAccessor.create(-64, 384);

        VillageSite first = null;
        int found = 0, totalHouses = 0, zombies = 0;
        Map<String, Integer> pieceKinds = new TreeMap<>();
        for (int ring = 0; ring < 12 && found < wanted; ring++)
            for (int gx = -ring; gx <= ring && found < wanted; gx++)
                for (int gz = -ring; gz <= ring && found < wanted; gz++) {
                    if (Math.max(Math.abs(gx), Math.abs(gz)) != ring) continue;
                    int cx = gx * 768 + 1, cz = gz * 768 + 1;
                    VillageSite v = Worldgen.villageIn(seed, cx, cz);
                    ChunkPos proposed = ((BasinVillagePlacement) set.placement()).getPotentialStructureChunk(seed, cx, cz);
                    if (v == null) {
                        check(!Worldgen.villageStart(seed, proposed.x, proposed.z), "region without village rejects its corner chunk");
                        continue;
                    }
                    found++;
                    check(proposed.x == v.chunkX && proposed.z == v.chunkZ, "placement proposes the planned chunk");
                    check(Worldgen.villageStart(seed, v.chunkX, v.chunkZ) && !Worldgen.villageStart(seed, v.chunkX + 1, v.chunkZ), "only the planned chunk");
                    StructureStart start = village.generate(access, generator, source, random, templates, seed, new ChunkPos(v.chunkX, v.chunkZ), 0, heights, village.biomes()::contains);
                    check(start.isValid(), "village generates at " + v.chunkX + "," + v.chunkZ);
                    if (!start.isValid()) continue;
                    if (first == null) first = v;
                    Worldgen.overworld = noise;
                    check(Worldgen.allowStructure(access, noise, seed, village, start), "mod allows its village");
                    Worldgen.overworld = generator;
                    double far = 0;
                    int houses = 0, offGround = 0, rigid = 0, low = 999, high = -999;
                    boolean zombie = false;
                    for (var piece : start.getPieces()) {
                        var box = piece.getBoundingBox();
                        for (int px : new int[] {box.minX(), box.maxX() + 1}) for (int pz : new int[] {box.minZ(), box.maxZ() + 1})
                            far = Math.max(far, v.pad(px, pz));
                        String name = ((PoolElementStructurePiece) piece).getElement().toString();
                        if (name.contains("zombie")) zombie = true;
                        if (name.contains("village/plains/houses/") || name.contains("zombie/houses/")) houses++;
                        if (name.contains("root_lamp")) pieceKinds.merge("root lamp", 1, Integer::sum);
                        if (name.contains("plains_lamp_1")) pieceKinds.merge("plains lamp", 1, Integer::sum);
                        if (name.contains("streets/")) pieceKinds.merge("street", 1, Integer::sum);
                        if (name.contains("town_centers/")) pieceKinds.merge("town centre", 1, Integer::sum);
                        if (name.contains("villagers")) pieceKinds.merge("villager", 1, Integer::sum);
                        if (name.contains("iron_golem")) pieceKinds.merge("golem", 1, Integer::sum);
                        // A vanilla house keeps its floor one block below the surface the start was projected to.
                        if (name.contains("houses/")) {
                            rigid++;
                            low = Math.min(low, box.minY() - v.padY);
                            high = Math.max(high, box.minY() - v.padY);
                            if (box.minY() < v.padY - 2 || box.minY() > v.padY + 2) offGround++;
                        }
                    }
                    if (zombie) zombies++;
                    totalHouses += houses;
                    check(far <= VillageSite.A + 1e-6, "pieces on the pad, farthest " + far);
                    check(offGround == 0, offGround + "/" + rigid + " house floors off the pad height");
                    System.out.printf(Locale.ROOT, "village %d,%d at %d,%d padY %d: pieces %d houses %d, house floor rel pad %d..%d, farthest corner %.1f of %.1f%s%n",
                        gx, gz, v.chunkX * 16, v.chunkZ * 16, v.padY, start.getPieces().size(), houses, low, high, far, VillageSite.A, zombie ? " (zombie)" : "");
                }
        check(found == wanted, "found " + found + " of " + wanted + " villages");
        // A world with Generate Structures off: no site, so no pad, paths, dock or locate line either.
        BasinLayout.useVillages(false);
        BasinLayout.useBiomes(seed, Worldgen.biomes(source, random));
        check(first != null && Worldgen.villageIn(seed, first.chunkX, first.chunkZ) == null
            && !Worldgen.villageStart(seed, first.chunkX, first.chunkZ), "no village when structures are off");
        BasinLayout.useVillages(true);
        System.out.println("villages " + found + " avg houses " + (found == 0 ? 0 : totalHouses / (double) found) + " zombie " + zombies + " pieces " + pieceKinds);
        strongholds(access, noise, source, random, templates, heights, seed);
        System.out.println(failures == 0 ? "CHECK OK" : "CHECK FAILED " + failures);
        storage.close();
        System.exit(failures == 0 ? 0 : 1);
    }
}
