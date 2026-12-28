package forest.yggdrasil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.material.Fluids;

public final class Worldgen {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME,
        Identifier.fromNamespaceAndPath("yggdrasil", "basin"));
    /** Generator of the loaded Overworld; set when the level loads, used to tell Overworld structure checks apart. */
    static volatile ChunkGenerator overworld;
    /** Structure state of the loaded Overworld, used to tell finite concentric-ring strongholds from infinite modded ones. */
    static volatile net.minecraft.world.level.chunk.ChunkGeneratorStructureState overworldStructureState;
    /** Seed of the loaded Overworld, for the base-height hook, which is not handed the seed. */
    static volatile long overworldSeed;
    /** Registries of the loaded Overworld, for structure checks that are handed a narrower lookup. */
    static volatile net.minecraft.core.RegistryAccess overworldRegistries;
    private static final java.util.concurrent.atomic.AtomicBoolean NO_REGISTRIES_REPORTED = new java.util.concurrent.atomic.AtomicBoolean();

    public static boolean isOverworldGenerator(ChunkGenerator generator) {
        return generator != null && generator == overworld;
    }

    /** MC 26.4 removed grass_block from #minecraft:dirt; match both so groves, ground lights, and boulders work on grass. */
    static boolean isSoil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(BlockTags.DIRT);
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState(),
        WATER = Blocks.WATER.defaultBlockState(), GRASS = Blocks.GRASS_BLOCK.defaultBlockState(),
        DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState FALL_TOP = Fluids.WATER.getFlowing(7).createLegacyBlock(),
        FALLING = Fluids.WATER.getFlowing(8).createLegacyBlock();
    private static final Block[] BANDS = {Blocks.TERRACOTTA, Blocks.DYED_TERRACOTTA.orange(), Blocks.DYED_TERRACOTTA.orange(),
        Blocks.DYED_TERRACOTTA.red(), Blocks.TERRACOTTA, Blocks.DYED_TERRACOTTA.yellow(), Blocks.DYED_TERRACOTTA.white(),
        Blocks.DYED_TERRACOTTA.orange(), Blocks.DYED_TERRACOTTA.red(), Blocks.DYED_TERRACOTTA.red(), Blocks.DYED_TERRACOTTA.brown(),
        Blocks.DYED_TERRACOTTA.lightGray()};

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final java.util.concurrent.atomic.AtomicBoolean NO_REGION_REPORTED = new java.util.concurrent.atomic.AtomicBoolean();

    private Worldgen() {}

    /**
     * Terrain was built without a world region, so no basin could be cut. Reported once per game run, with the caller,
     * to learn whether that is a real chunk (a basin would be missing there) or only a height probe.
     */
    public static void terrainWithoutRegion(ChunkGenerator generator, ChunkPos pos) {
        if (isOverworldGenerator(generator) && NO_REGION_REPORTED.compareAndSet(false, true))
            LOGGER.error("Terrain built without a world region at chunk {}; no basin terrain was applied there", pos,
                new Throwable("caller of buildTerrain"));
    }

    /** Water class of a biome holder: 0 = dry land, 1 = shore/river/swamp, 2 = sea. Never downgrades path heuristic. */
    static int waterOf(Holder<Biome> holder, boolean useTags) {
        int base = holder.unwrapKey().map(k -> BasinLayout.waterOf(k.identifier().getPath())).orElse(0);
        if (!useTags) return base;
        if (holder.is(BiomeTags.IS_OCEAN) || holder.is(BiomeTags.IS_DEEP_OCEAN)) return 2;
        if (base < 1 && (holder.is(BiomeTags.IS_BEACH) || holder.is(BiomeTags.IS_RIVER)
            || holder.is(YggdrasilCommon.C_IS_SWAMP) || holder.is(YggdrasilCommon.C_IS_BEACH)
            || holder.is(YggdrasilCommon.C_IS_RIVER) || holder.is(YggdrasilCommon.C_IS_OCEAN)
            || holder.is(YggdrasilCommon.C_IS_SHALLOW_OCEAN))) {
            return 1;
        }
        return base;
    }

    /** Vanilla/modded biome lookup for the patchwork outline: the biome source at Y=64, as a stable per-biome id. */
    static BasinLayout.Biomes biomes(net.minecraft.world.level.biome.BiomeSource source, RandomState random) {
        var resolver = source.createUncachedResolver(random);
        Map<Holder<Biome>, Integer> pathWater = new ConcurrentHashMap<>();
        Map<Holder<Biome>, Integer> tagWater = new ConcurrentHashMap<>();
        return new BasinLayout.Biomes() {
            @Override public int at(int x, int z) {
                return resolver.getNoiseBiome(x >> 2, 16, z >> 2).unwrapKey().map(k -> k.identifier().hashCode()).orElse(0);
            }
            @Override public int water(int x, int z) {
                Holder<Biome> holder = resolver.getNoiseBiome(x >> 2, 16, z >> 2);
                boolean useTags = BasinLayout.waterRule() == BasinLayout.WaterRule.TAGS;
                Map<Holder<Biome>, Integer> cache = useTags ? tagWater : pathWater;
                Integer cached = cache.get(holder);
                if (cached != null) return cached;
                int val = waterOf(holder, useTags);
                cache.put(holder, val);
                return val;
            }
        };
    }

    /** Layout of the basin this chunk belongs to, or null when the chunk is too far away for any edit to reach it. */
    private static BasinLayout layout(long seed, int x0, int z0) {
        Basin basin = Basin.at(seed, x0 + 8, z0 + 8);
        return basin.reaches(x0 + 8, z0 + 8, 40) ? basin.layout(seed) : null;
    }

    /** Marks the columns of a chunk that take the basin biome; false when none does and the sections can be left alone. */
    static boolean biomeMark(BasinLayout layout, int x0, int z0, boolean[] mark) {
        boolean any = false;
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            boolean in = layout.inBiome(x0 + i, z0 + j);
            mark[i * 16 + j] = in;
            any |= in;
        }
        return any;
    }

    // ------------------------------------------------------------------ terrain (end of the carver step)

    /** Runs after vanilla carvers, so caves and ravines cut earlier are sealed along with aquifer water. */
    public static void terrain(WorldGenRegion region, RandomState state, ChunkAccess chunk) {
        if (region.getLevel().dimension() != Level.OVERWORLD) return;
        long seed = region.getSeed();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BasinLayout layout = layout(seed, x0, z0);
        if (layout == null || !layout.touchesChunk(x0, z0)) return;
        // MC 26.4 ChunkTerrainBuilder writes sections directly without updating WORLD_SURFACE_WG / OCEAN_FLOOR_WG;
        // chunks touched at STRUCTURE_STARTS can hold stale all-zero heightmaps until ChunkStatusTasks primes them
        // after buildTerrain returns. Re-prime both here so carving always sees the true vanilla surface height.
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        int sea = region.getSeaLevel(), minY = chunk.getMinY() + 1, maxY = chunk.getMaxY() - 1;
        var pos = new BlockPos.MutableBlockPos();

        int[] top = new int[256], seabed = new int[256];
        boolean[] wet = new boolean[256];
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            int k = i * 16 + j;
            top[k] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, i, j);
            seabed[k] = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, i, j);
            wet[k] = !chunk.getBlockState(pos.set(x0 + i, top[k], z0 + j)).getFluidState().isEmpty();
        }
        // Plan the chunk plus a one-block border. Border columns use the lowest plausible rim, so seals run deep enough.
        Terrain.Column[] plan = new Terrain.Column[18 * 18];
        boolean changed = false;
        for (int i = -1; i <= 16; i++) for (int j = -1; j <= 16; j++) {
            boolean inner = i >= 0 && i < 16 && j >= 0 && j < 16;
            int ci = Math.max(0, Math.min(15, i)), cj = Math.max(0, Math.min(15, j));
            int t = inner ? top[i * 16 + j] : Math.min(top[ci * 16 + cj], sea + 4);
            Terrain.Column c = new Terrain.Column();
            Terrain.plan(layout, x0 + i, z0 + j, t, sea, c);
            plan[(i + 1) * 18 + j + 1] = c;
            if (inner && c.processed()) changed = true;
            // A chunk holding only the sea channel's side walls still has to seal them.
            if (inner && layout.seaChannel(x0 + i + .5, z0 + j + .5) < layout.seaHalf() + 4) changed = true;
        }
        if (!changed) return;

        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            Terrain.Column c = plan[(i + 1) * 18 + j + 1];
            int x = x0 + i, z = z0 + j, k = i * 16 + j;
            if (!c.processed()) {
                // Dry ground beside the sea channel: fill any cave or gap below the top so sea water cannot drain away.
                if (!wet[k] && layout.seaChannel(x + .5, z + .5) < layout.seaHalf() + 4)
                    for (int h = Math.max(minY, sea - 8); h < top[k]; h++) {
                        BlockState old = chunk.getBlockState(pos.set(x, h, z));
                        if (old.isAir() || !old.getFluidState().isEmpty()) chunk.setBlockState(pos, STONE, 0);
                    }
                continue;
            }
            // Open sea along the sea channel already is the channel: leave it as it is.
            if (c.kind == Terrain.Kind.WATER && c.water == sea - 1 && wet[k] && seabed[k] <= c.y) continue;
            BlockState oldTop = chunk.getBlockState(pos.set(x, top[k], z)), oldSub = chunk.getBlockState(pos.set(x, top[k] - 1, z));
            int y = Math.max(minY + 6, Math.min(maxY, c.y));
            int lowest = y;
            for (int n : new int[] {(i + 2) * 18 + j + 1, i * 18 + j + 1, (i + 1) * 18 + j + 2, (i + 1) * 18 + j}) {
                if (plan[n].processed()) lowest = Math.min(lowest, plan[n].y);
            }
            int seal = Math.min(y - 4, lowest - 2);
            if (wet[k]) seal = Math.min(seal, seabed[k]);
            // Raised ground (ridge, raised rim, fans) is solid all the way down to the old surface, never a shell.
            if (y > top[k]) seal = Math.min(seal, top[k] + 1);
            seal = Math.max(seal, minY);

            int clear = Math.min(maxY, Math.max(top[k], c.water));
            for (int h = y + 1; h <= clear; h++) chunk.setBlockState(pos.set(x, h, z), h <= c.water ? WATER : AIR, 0);
            for (int h = seal; h < y; h++) {
                BlockState old = chunk.getBlockState(pos.set(x, h, z));
                if (old.isAir() || !old.getFluidState().isEmpty() || old.canBeReplaced()) chunk.setBlockState(pos, STONE, 0);
            }
            int drop = y - lowest;
            boolean red = layout.style == BasinLayout.CliffStyle.TERRACOTTA && drop >= 3 && c.kind != Terrain.Kind.WATER;
            if (red) for (int h = lowest; h < y; h++) chunk.setBlockState(pos.set(x, h, z), band(layout, x, h, z), 0);
            if (c.keepsTop() && !wet[k]) continue;
            if (c.kind == Terrain.Kind.BERM || c.kind == Terrain.Kind.BAND && drop <= 2 && y > top[k] && !c.path) {
                // Raised ground wears the surface of the biome it rises from: grass, sand, snow, mud.
                boolean natural = !wet[k] && oldTop.getFluidState().isEmpty() && !oldTop.isAir();
                BlockState face = natural ? oldTop : GRASS, under = natural && oldSub.getFluidState().isEmpty() && !oldSub.isAir() ? oldSub : DIRT;
                if (drop > 3 && c.kind == Terrain.Kind.BERM) face = under.is(BlockTags.SAND) ? Blocks.SANDSTONE.defaultBlockState() : STONE;
                chunk.setBlockState(pos.set(x, y, z), face, 0);
                for (int h = y - 1; h >= Math.max(seal, y - 3); h--) chunk.setBlockState(pos.set(x, h, z), under.is(BlockTags.SAND) && h < y - 2 ? Blocks.SANDSTONE.defaultBlockState() : under, 0);
                continue;
            }
            long hash = Noise.hash(layout.seed + 7, x, z);
            BlockState surface = surface(layout, c, drop, x, y, z, hash);
            chunk.setBlockState(pos.set(x, y, z), surface, 0);
            if (surface.is(Blocks.GRASS_BLOCK) || surface.is(Blocks.DIRT_PATH) || surface.is(Blocks.COARSE_DIRT))
                for (int h = y - 1; h >= y - 3; h--) {
                    BlockState old = chunk.getBlockState(pos.set(x, h, z));
                    if (!red || old.isAir()) chunk.setBlockState(pos, DIRT, 0);
                }
        }

        // Bridge decks: over gorge creeks at meadow height, and boardwalks just above lakes. Shroomlight hangs under the
        // higher ones, never in the water.
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            Terrain.Column c = plan[(i + 1) * 18 + j + 1];
            if (c.deck == Terrain.NONE || c.deck <= c.y) continue;
            int x = x0 + i, z = z0 + j;
            // Lamps hang below a deck, but not below a raised boardwalk over water (0.9.4): they would stop the boats.
            boolean overWater = c.water != Terrain.NONE && c.deck - 1 <= c.water + 2 && layout.rules.riverNetwork();
            BlockState deckBlock = Blocks.DARK_OAK_WOOD.defaultBlockState();
            if (overWater && c.deck > c.water + 1) {
                // Where a raised boardwalk climbs, the step is a stair that faces uphill, away from the lower column.
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    Terrain.Column lower = plan[(i + 1 + d.getStepX()) * 18 + j + 1 + d.getStepZ()];
                    if (lower.deck == c.deck - 1 && lower.water != Terrain.NONE) {
                        deckBlock = Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d.getOpposite());
                        break;
                    }
                }
            }
            chunk.setBlockState(pos.set(x, c.deck, z), deckBlock, 0);
            if (Math.floorMod(x + z, 7) == 0 && c.deck - 1 > Math.max(c.y, c.water) && !overWater)
                chunk.setBlockState(pos.set(x, c.deck - 1, z), Blocks.SHROOMLIGHT.defaultBlockState(), 0);
        }

        // Springs and falling sheets of the waterfalls, placed whole so they show at once.
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            int x = x0 + i, z = z0 + j, w = Terrain.waterfall(layout, x, z);
            int spring = w == 0 ? 0 : Terrain.springY(layout, x, z, sea);
            if (w == 1) chunk.setBlockState(pos.set(x, spring, z), WATER, 0);
            if (w == 2) {
                Terrain.Column c = plan[(i + 1) * 18 + j + 1];
                int bottom = (c.water != Terrain.NONE ? c.water : c.y) + 1;
                chunk.setBlockState(pos.set(x, spring, z), FALL_TOP, 0);
                for (int h = spring - 1; h >= bottom; h--) chunk.setBlockState(pos.set(x, h, z), FALLING, 0);
            }
        }

        // Basin biome over the edited columns, from Y=-32 up (MC 26.4 stores 16x16x16 per-block biomes per section).
        boolean[] mark = new boolean[256];
        if (biomeMark(layout, x0, z0, mark)) {
            var biome = region.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(BIOME);
            for (int index = 0; index < chunk.getSectionsCount(); index++) {
                int sy = chunk.getSectionYFromSectionIndex(index) * 16;
                if (sy + 15 < -32) continue;
                var section = chunk.getSection(index);
                section.fillBiome((bx, by, bz) -> mark[(bx & 15) * 16 + (bz & 15)] && by >= -32
                        ? biome : section.getBiome(bx & 15, by & 15, bz & 15),
                    x0, sy, z0);
            }
        }
    }

    private static BlockState surface(BasinLayout layout, Terrain.Column c, int drop, int x, int y, int z, long hash) {
        double roll = Noise.unit(hash);
        switch (c.kind) {
            case WATER -> {
                if (c.pool) return (roll < .55 ? Blocks.SAND : roll < .75 ? Blocks.CLAY : Blocks.GRAVEL).defaultBlockState();
                return (roll < .55 ? Blocks.GRAVEL : roll < .8 ? Blocks.SAND : roll < .93 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
            }
            case FORD -> {
                return (roll < .6 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
            }
            case OUTER, SPINE -> {
                if (drop <= 1) return GRASS;
                return roll < .25 ? Blocks.ANDESITE.defaultBlockState() : STONE;
            }
            default -> {
                if (c.path && drop <= 1) return (roll < .82 ? Blocks.DIRT_PATH : Blocks.COARSE_DIRT).defaultBlockState();
                if (drop <= 2) return GRASS;
                if (layout.style == BasinLayout.CliffStyle.TERRACOTTA) return band(layout, x, y, z);
                return roll < .22 ? Blocks.ANDESITE.defaultBlockState() : STONE;
            }
        }
    }

    private static BlockState band(BasinLayout layout, int x, int y, int z) {
        double wobble = 4 * Noise.fbm(layout.seed + 81, x, z, 60, 1);
        int i = Math.floorMod((int) Math.floor((y + wobble) / 3), BANDS.length);
        return BANDS[i].defaultBlockState();
    }

    // ------------------------------------------------------------------ decoration (end of the feature step)

    public static void decorate(WorldGenLevel region, ChunkAccess chunk, StructureManager structures) {
        if (region.getLevel().dimension() != Level.OVERWORLD) return;
        ChunkGenerator generator = region.getLevel().getChunkSource().getGenerator();
        if (!(generator instanceof NoiseBasedChunkGenerator)) return;
        long seed = region.getSeed();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BasinLayout layout = layout(seed, x0, z0);
        if (layout == null) return;
        TreeShape tree = layout.tree();
        ServerLevel level = region.getLevel();
        boolean buildings = level.structureManager().shouldGenerateStructures();
        // Basin branches are planned first so the small trees and flowers can keep off them. A keeper's house is a
        // building: with Generate Structures off the branches are still there, but bare.
        List<BranchShape> branches = ExpeditionWorldOrigin.fallen(level) && layout.touchesChunk(x0, z0)
            ? FallenBranches.of(layout, buildings) : List.of();
        if (layout.touchesChunk(x0, z0)) {
            groves(region, generator, layout, tree, branches, x0, z0);
            int sea = region.getSeaLevel();
            for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++)
                if (Terrain.waterfall(layout, x0 + i, z0 + j) != 0)
                    region.scheduleTick(new BlockPos(x0 + i, Terrain.springY(layout, x0 + i, z0 + j, sea), z0 + j), Fluids.WATER, 2);
            logs(region, layout, x0, z0);
            boulders(region, layout, x0, z0);
            var portals = portalRooms(level, structures, chunk.getPos());
            for (BranchShape branch : branches)
                BranchBlocks.place(region, branch, chunk.getPos().getMinBlockX() >> 4, chunk.getPos().getMinBlockZ() >> 4, portals);
            flowers(region, chunk, layout, branches, x0, z0);
            dock(region, layout, x0, z0);
        }
        var rooms = portalRooms(level, structures, chunk.getPos());
        TreeWood wood = TreeWood.forLevel(level);
        WorldTree.draw(region, chunk, tree, rooms, wood);
        HeartwoodPlan heartwood = Heartwood.draw(region, chunk, layout, wood);
        if (ExpeditionWorldOrigin.canopy(level) && buildings)
            CanopyWalk.draw(level, layout, chunk, wood, heartwood);
        if (ExpeditionWorldOrigin.landings(level) && layout.touchesChunk(x0,z0)) {
            var village = layout.village();
            if (village != null) {
                var plan = village.landing(layout);
                OldLanding.draw(region, chunk.getPos(), rooms, plan.landing(), false);
                RiverJournal.draw(region, chunk.getPos(), plan);
            } else if (layout.abandoned() != null) {
                OldLanding.draw(region, chunk.getPos(), rooms, layout.abandoned().landing(), true);
            }
        }
    }

    /** Wood of a creek-bank log: the basin's own small-tree mix, with now and then a spruce. */
    private static Block logWood(BasinLayout layout, int roll) {
        if (roll < 120) return Blocks.SPRUCE_LOG;
        boolean red = layout.style == BasinLayout.CliffStyle.TERRACOTTA;
        if (red) return roll < 560 ? Blocks.OAK_LOG : Blocks.ACACIA_LOG;
        return roll < 520 ? Blocks.BIRCH_LOG : Blocks.OAK_LOG;
    }

    /** Fallen logs and the old Yggdrasil limb, the parts inside this chunk, lying on the floor with moss and fungi. */
    private static void logs(WorldGenLevel region, BasinLayout layout, int x0, int z0) {
        var pos = new BlockPos.MutableBlockPos();
        var bank = new Terrain.Column();
        for (BasinLayout.Log log : layout.logs()) {
            boolean limb = log.wood() < 0, bridge = log.wood() == BasinLayout.Log.BRIDGE;
            int sx = log.alongX() ? log.len() : log.rows(), sz = log.alongX() ? log.rows() : log.len();
            if (log.x() + sx <= x0 || log.x() >= x0 + 16 || log.z() + sz <= z0 || log.z() >= z0 + 16) continue;
            Block wood = limb ? Blocks.DARK_OAK_LOG : logWood(layout, log.wood());
            BlockState body = wood.defaultBlockState().setValue(RotatedPillarBlock.AXIS, log.alongX() ? Direction.Axis.X : Direction.Axis.Z);
            for (int a = 0; a < log.len(); a++) for (int r = 0; r < log.rows(); r++) {
                int x = log.alongX() ? log.x() + a : log.x() + r, z = log.alongX() ? log.z() + r : log.z() + a;
                if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
                int y = layout.floorY(x + .5, z + .5) + 1;
                // A bridge spans the creek at one height; on a bank a block lower its end sags onto the ground. The bank
                // height comes from the terrain plan, which shapes creek banks below the plain floor height.
                if (bridge) {
                    if (a < 3 || a >= log.len() - 3) {
                        Terrain.plan(layout, x, z, 70, region.getSeaLevel(), bank);
                        y = Math.min(log.deck(), bank.y + 1);
                    } else y = log.deck();
                }
                long h = Noise.hash(layout.seed + 231, x, z);
                // The ends of a limb are broken off unevenly.
                if (limb && (a == 0 || a == log.len() - 1) && (h & 3) == 0) continue;
                // A bridge limb is round: the side rows stop short of the ends and are one block high.
                if (bridge && r != 1 && (a == 0 || a == log.len() - 1)) continue;
                int layers = bridge && r != 1 ? 1 : log.layers();
                int top = y;
                for (int l = 0; l < layers; l++) {
                    BlockState old = region.getBlockState(pos.set(x, y + l, z));
                    if (!old.isAir() && !old.canBeReplaced()) break;
                    region.setBlock(pos, body, 2);
                    top = y + l + 1;
                }
                if (top == y) continue;
                BlockState above = region.getBlockState(pos.set(x, top, z));
                if (!above.isAir() && !above.canBeReplaced()) continue;
                // Moss only: mushrooms on a log in daylight would pop off at the first block update.
                if (Noise.unit(Noise.mix(h)) < (limb ? .55 : .4)) region.setBlock(pos, Blocks.MOSS_CARPET.defaultBlockState(), 2);
            }
        }
    }

    /** The parts of the mossy root boulders inside this chunk: rounded, half sunk, moss on top. Water and wood stay. */
    private static void boulders(WorldGenLevel region, BasinLayout layout, int x0, int z0) {
        var pos = new BlockPos.MutableBlockPos();
        for (BasinLayout.Boulder b : layout.boulders()) {
            int rr = (int) Math.ceil(b.r()) + 1;
            if (b.x() + rr < x0 || b.x() - rr > x0 + 15 || b.z() + rr < z0 || b.z() - rr > z0 + 15) continue;
            double cy = b.y() + .2, ry = b.r() * .75;
            for (int x = Math.max(x0, b.x() - rr); x <= Math.min(x0 + 15, b.x() + rr); x++)
                for (int z = Math.max(z0, b.z() - rr); z <= Math.min(z0 + 15, b.z() + rr); z++) {
                    double dx = x + .5 - (b.x() + .5), dz = z + .5 - (b.z() + .5);
                    for (int y = b.y() - 2; y <= b.y() + rr; y++) {
                        long h = Noise.hash(layout.seed + 245, x * 31 + y, z);
                        double rough = 1 + (Noise.unit(h) - .5) * .25;
                        if (inBoulder(dx, y + .5 - cy, dz, b.r(), ry) > rough) continue;
                        BlockState old = region.getBlockState(pos.set(x, y, z));
                        if (!old.getFluidState().isEmpty() || old.is(BlockTags.LOGS) || old.is(YggdrasilCommon.WOOD_TAG)) continue;
                        if (!old.isAir() && !old.canBeReplaced() && !isSoil(old) && !old.is(BlockTags.BASE_STONE_OVERWORLD)) continue;
                        boolean top = inBoulder(dx, y + 1.5 - cy, dz, b.r(), ry) > rough;
                        double roll = Noise.unit(Noise.mix(h));
                        BlockState state = top ? (roll < .7 ? Blocks.MOSS_BLOCK : Blocks.MOSSY_COBBLESTONE).defaultBlockState()
                            : (roll < .55 ? Blocks.MOSSY_COBBLESTONE : roll < .8 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState();
                        region.setBlock(pos, state, 2);
                    }
                }
        }
    }

    private static double inBoulder(double dx, double dy, double dz, double r, double ry) {
        return (dx * dx + dz * dz) / (r * r) + dy * dy / (ry * ry);
    }

    private static final Block[] WET_FLOWERS = {Blocks.FERN, Blocks.FERN, Blocks.MOSS_CARPET, Blocks.BLUE_ORCHID, Blocks.LILY_OF_THE_VALLEY};
    private static final Block[] DRY_FLOWERS = {Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY};

    /**
     * Flower patches on the basin floor, following the wet: ferns, moss and orchids near water, meadow flowers on the
     * drier ground. Each patch has one main kind with a few others mixed in. Paths and cliffs stay bare, open meadows
     * get fewer patches.
     */
    private static void flowers(WorldGenLevel region, ChunkAccess chunk, BasinLayout layout, List<BranchShape> branches,
            int x0, int z0) {
        var pos = new BlockPos.MutableBlockPos();
        var shape = new BasinLayout.Shape();
        double threshold = layout.openMeadow ? .36 : .26;
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            int x = x0 + i, z = z0 + j;
            double patch = Noise.fbm(layout.seed + 251, x, z, 36, 2);
            if (patch < threshold) continue;
            long h = Noise.hash(layout.seed + 253, x, z);
            if (Noise.unit(h) >= .35 * Math.min(1, (patch - threshold) / .12)) continue;
            double cx = x + .5, cz = z + .5;
            VillageSite village = layout.village();
            if (layout.walkDistance(cx, cz) < 2.5
                || village != null && (village.pad(cx, cz) < village.a || village.pathDistance(cx, cz) < 2.5)) continue;
            layout.shape(cx, cz, shape);
            if (shape.u < layout.band(cx, cz, shape.hw) + 3) continue;
            double wet = layout.waterEdge(cx, cz, null);
            if (wet < .5 || FallenBranches.near(branches, cx, cz, 2)) continue;
            int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, i, j);
            if (!region.getBlockState(pos.set(x, y, z)).is(Blocks.GRASS_BLOCK)) continue;
            if (!region.getBlockState(pos.set(x, y + 1, z)).isAir()) continue;
            Block[] kinds = wet < 9 ? WET_FLOWERS : DRY_FLOWERS;
            // One main kind per patch cell, a quarter of the flowers drawn from the rest.
            long cell = Noise.hash(layout.seed + 255, Math.floorDiv(x, 24), Math.floorDiv(z, 24));
            int kind = Noise.unit(Noise.mix(h)) < .75 ? (int) (Noise.unit(cell) * kinds.length) : (int) (Noise.unit(Noise.mix(h ^ 9)) * kinds.length);
            region.setBlock(pos, kinds[Math.min(kinds.length - 1, kind)].defaultBlockState(), 2);
        }
    }

    /**
     * The parts of the village dock inside this chunk: a pier three planks wide one block above the water, dark oak
     * posts down to the bed, lanterns at the far end, a barrel (the fisherman's job site) and a composter.
     */
    private static void dock(WorldGenLevel region, BasinLayout layout, int x0, int z0) {
        VillageSite village = layout.village();
        if (village == null || village.dock == null) return;
        VillageSite.Dock d = village.dock;
        int deck = layout.waterY + 1;
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i <= d.length(); i++) for (int w = -1; w <= 1; w++) {
            int x = d.x() + d.ax() * i - d.az() * w, z = d.z() + d.az() * i + d.ax() * w;
            if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
            region.setBlock(pos.set(x, deck, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            for (int h = deck + 1; h <= deck + 2; h++) region.setBlock(pos.set(x, h, z), AIR, 2);
            if (w != 0 && i > 0 && (i % 3 == 0 || i == d.length()))
                for (int h = deck - 1; h >= deck - 6; h--) {
                    BlockState old = region.getBlockState(pos.set(x, h, z));
                    if (!old.isAir() && old.getFluidState().isEmpty()) break;
                    region.setBlock(pos, Blocks.DARK_OAK_LOG.defaultBlockState(), 2);
                }
            if (w != 0 && i == d.length()) {
                region.setBlock(pos.set(x, deck + 1, z), Blocks.OAK_FENCE.defaultBlockState(), 2);
                region.setBlock(pos.set(x, deck + 2, z), Blocks.LANTERN.defaultBlockState(), 2);
            }
            if (i == 1 && w == -1) region.setBlock(pos.set(x, deck + 1, z), Blocks.BARREL.defaultBlockState(), 2);
            if (i == 1 && w == 1) region.setBlock(pos.set(x, deck + 1, z), Blocks.COMPOSTER.defaultBlockState(), 2);
        }
    }

    /** Small trees by the cliff feet and in groves, kept off the creek, the paths and the open ground around the trunk. */
    private static void groves(WorldGenLevel region, ChunkGenerator generator, BasinLayout layout, TreeShape tree,
            List<BranchShape> branches, int x0, int z0) {
        var features = region.registryAccess().lookupOrThrow(Registries.FEATURE);
        var random = new WorldgenRandom(new LegacyRandomSource(0));
        var shape = new BasinLayout.Shape();
        for (int ci = 0; ci < 4; ci++) for (int cj = 0; cj < 4; cj++) {
            long h = Noise.hash(layout.seed + 73, (x0 >> 2) + ci, (z0 >> 2) + cj);
            int x = x0 + ci * 4 + (int) (h & 3), z = z0 + cj * 4 + (int) ((h >> 2) & 3);
            double cx = x + .5, cz = z + .5;
            if (Math.hypot(cx - layout.treeX, cz - layout.treeZ) < tree.groundReach + 10) continue;
            if (layout.waterEdge(cx, cz, null) < 4 || layout.walkDistance(cx, cz) < (layout.openMeadow ? 28 : 7)) continue;
            if (layout.nearBridge(cx, cz, 5) || layout.nearBoulder(cx, cz, 4)) continue;   // room for the limb and boulders
            if (layout.nearVillage(cx, cz, 8) || FallenBranches.near(branches, cx, cz, 4)) continue;
            layout.shape(cx, cz, shape);
            double density;
            if (shape.u < 0) density = layout.nearSpine(cx, cz, -20) ? .42 : 0;
            else {
                double band = layout.band(cx, cz, shape.hw), foot = shape.u - band;
                double grove = Noise.fbm(layout.seed + 71, cx, cz, 90, 2);
                density = foot < 0 ? .12 : foot < 30 ? .5 : grove > .22 ? .42 : grove > .05 ? .1 : .015;
            }
            if (layout.openMeadow) density *= .10;
            if (layout.onRamp(cx, cz, 4)) density *= .25;
            // Separate hash: the low bits of h already placed the candidate inside its cell.
            if (Noise.unit(Noise.mix(h ^ 0x9E3779B97F4A7C15L)) >= density) continue;
            BlockPos at = new BlockPos(x, region.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), z);
            if (!isSoil(region.getBlockState(at.below()))) continue;
            String id = pick(layout, Noise.unit(Noise.hash(layout.seed + 77, x, z)));
            Holder<Feature> feature = features.get(ResourceKey.create(Registries.FEATURE,
                Identifier.withDefaultNamespace(id))).orElse(null);
            if (feature == null) continue;
            random.setSeed(Noise.hash(layout.seed + 79, x, z));
            feature.value().place(region, generator, random, at);
        }
    }

    private static String pick(BasinLayout layout, double roll) {
        for (int i = 0; i < layout.palette.length; i++) {
            roll -= layout.paletteWeight[i];
            if (roll < 0) return layout.palette[i];
        }
        return layout.palette[layout.palette.length - 1];
    }

    // ------------------------------------------------------------------ structures

    private static boolean validStart(StructureStart start) {
        return start != null && !start.getPieces().isEmpty();
    }

    /** Half-width around the giant tree axis where infinite modded strongholds defer to Heartwood/Canopy Walk. */
    static final int TRUNK_EXCLUDE_BLOCKS = (int) Math.ceil(TreeShape.TRUNK_R) + 48;

    /** Rejects a generated structure start whose bounding box reaches into a basin. Vanilla strongholds are always kept. */
    public static boolean allowStructure(Holder<Structure> holder, ChunkGenerator generator, long seed, Structure structure, StructureStart start) {
        VillageSite.Size size = townSize(holder);
        if (validStart(start) && size != null)
            return generator instanceof NoiseBasedChunkGenerator && (overworld == null || generator == overworld)
                && ourStyle(holder) && villageStart(seed, start.getChunkPos().x(), start.getChunkPos().z(), size);
        if (!validStart(start) || generator != overworld || !(generator instanceof NoiseBasedChunkGenerator)) return true;
        boolean modpack = ExpeditionWorldOrigin.modpackOverworld();
        boolean moddedSink = modpack && moddedSinkStructure(structure, holder);
        if (!moddedSink && keep(holder, modpack)) return true;
        BoundingBox box = start.getBoundingBox();
        for (int gx = Math.floorDiv(box.minX(), Basin.CELL); gx <= Math.floorDiv(box.maxX(), Basin.CELL); gx++)
            for (int gz = Math.floorDiv(box.minZ(), Basin.CELL); gz <= Math.floorDiv(box.maxZ(), Basin.CELL); gz++) {
                Basin basin = Basin.cell(seed, gx, gz);
                double nx = Math.max(box.minX(), Math.min(box.maxX(), basin.x())), nz = Math.max(box.minZ(), Math.min(box.maxZ(), basin.z()));
                if (!basin.reaches(nx, nz, 10)) continue;
                BasinLayout layout = basin.layout(seed);
                if (moddedSink) {
                    if (overlapsTrunkCore(layout, box)) return false;
                } else if (layout.touchesStructureZone(box.minX(), box.minZ(), box.maxX(), box.maxZ(), 8)) {
                    return false;
                }
            }
        return true;
    }

    /** Same answer for /locate and explorer maps before the chunk exists: no starts inside a basin (or trunk core for modded strongholds). */
    public static boolean blockedStart(HolderGetter.Provider access, long seed, Structure structure, ChunkPos pos) {
        Holder<Structure> holder = findStructureHolder(access, structure);
        if (holder == null) return false;
        VillageSite.Size size = townSize(holder);
        if (size != null) return !ourStyle(holder) || !villageStart(seed, pos.x(), pos.z(), size);
        int x = pos.getMiddleBlockX(), z = pos.getMiddleBlockZ();
        Basin basin = Basin.at(seed, x, z);
        if (!basin.reaches(x, z, 10)) return false;
        boolean modpack = ExpeditionWorldOrigin.modpackOverworld();
        if (modpack && moddedSinkStructure(structure, holder)) {
            return nearTrunkCore(basin.layout(seed), x, z);
        }
        if (keep(holder, modpack)) return false;
        return basin.layout(seed).structureZone(x, z, 8);
    }

    static boolean moddedSinkStructure(Structure structure, Holder<Structure> holder) {
        if (structure instanceof StrongholdStructure) return false;
        if (holder.is(YggdrasilCommon.BLOCKED_IN_BASIN_TAG)) return false;
        if (!holder.is(YggdrasilCommon.SINK_UNDER_BASIN_TAG)) return false;
        return !hasConcentricRingsPlacement(holder);
    }

    static boolean hasConcentricRingsPlacement(Holder<Structure> holder) {
        var state = overworldStructureState;
        if (state == null) return false;
        for (var placement : state.getPlacementsForStructure(holder)) {
            if (placement instanceof net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement) {
                return true;
            }
        }
        return false;
    }

    static boolean overlapsTrunkCore(BasinLayout layout, BoundingBox box) {
        return box.maxX() >= layout.treeX - TRUNK_EXCLUDE_BLOCKS && box.minX() <= layout.treeX + TRUNK_EXCLUDE_BLOCKS
            && box.maxZ() >= layout.treeZ - TRUNK_EXCLUDE_BLOCKS && box.minZ() <= layout.treeZ + TRUNK_EXCLUDE_BLOCKS;
    }

    static boolean nearTrunkCore(BasinLayout layout, int x, int z) {
        return Math.abs(x - layout.treeX) <= TRUNK_EXCLUDE_BLOCKS && Math.abs(z - layout.treeZ) <= TRUNK_EXCLUDE_BLOCKS;
    }

    static Holder<Structure> findStructureHolder(HolderGetter.Provider access, Structure structure) {
        var registries = access instanceof net.minecraft.core.RegistryAccess full ? full : overworldRegistries;
        if (registries != null) return registries.lookupOrThrow(Registries.STRUCTURE).wrapAsHolder(structure);
        // Without a holder the start cannot be filtered: /locate and explorer maps may then point at a dropped one.
        if (NO_REGISTRIES_REPORTED.compareAndSet(false, true))
            LOGGER.error("No structure registry for a structure check; /locate may point at structures the basin removes");
        return null;
    }

    static VillageSite.Size townSize(Holder<Structure> holder) {
        Identifier id = holder.unwrapKey().map(ResourceKey::identifier).orElse(null);
        if (id == null || !id.getNamespace().equals("yggdrasil")) return null;
        String path = id.getPath().replace(NEW_STYLE, "rootbank_");
        for (VillageSite.Size size : VillageSite.Size.values()) if (size.structure.equals(path)) return size;
        return null;
    }

    private static final String NEW_STYLE = "rootbank2_";

    /** Whether this Rootbank structure is in the style this world builds: rootbank2_* from 1.3, rootbank_* before. */
    private static boolean ourStyle(Holder<Structure> holder) {
        return holder.unwrapKey().map(key -> key.identifier().getPath().startsWith(NEW_STYLE)).orElse(false)
            == BasinLayout.rules().reborn();
    }

    /** The planned village of the 12,288-block region holding chunk (cx,cz), or null. Cheap when the seed rolled none. */
    static VillageSite villageIn(long seed, int cx, int cz) {
        Basin basin = Basin.at(seed, cx * 16, cz * 16);
        return VillageSite.rolls(seed, basin, BasinLayout.rules()) ? basin.layout(seed).village() : null;
    }

    static boolean villageStart(long seed, int cx, int cz) {
        Basin basin = Basin.at(seed, cx * 16, cz * 16);
        if (!basin.reaches(cx * 16, cz * 16, 0)) return false;
        VillageSite v = villageIn(seed, cx, cz);
        return v != null && v.chunkX == cx && v.chunkZ == cz;
    }

    /** The planned start chunk, and the planned town size is this one. */
    static boolean villageStart(long seed, int cx, int cz, VillageSite.Size size) {
        if (!villageStart(seed, cx, cz)) return false;
        return villageIn(seed, cx, cz).size == size;
    }

    // ------------------------------------------------------------------ base height (structures, /locate)

    /**
     * Vanilla asks the generator for the ground height before a chunk exists (villages, portals, igloos). Outside the
     * rim that answer has to include the raised ridge, or a village start on the slope would end up buried.
     */
    public static int baseHeight(ChunkGenerator generator, int x, int z, int height) {
        if (generator != overworld) return height;
        long seed = overworldSeed;
        Basin basin = Basin.at(seed, x, z);
        if (!basin.reaches(x, z, 0)) return height;
        BasinLayout layout = basin.layout(seed);
        double u = layout.inside(x + .5, z + .5);
        if (u >= 0) {
            // Inside the basin only the village pad answers differently: the jigsaw start is placed before the floor is
            // dug. The value is the first free block above the planned ground, the same for every heightmap type since
            // the pad is dry. Everywhere else inside a basin the answer is unchanged.
            VillageSite v = layout.village();
            if (v == null || !v.covers(x + .5, z + .5, 0)) return height;
            Terrain.Column pad = new Terrain.Column();
            Terrain.plan(layout, x, z, height - 1, generator.getSeaLevel(), pad);
            return pad.y + 1;
        }
        if (u < -BasinLayout.BERM_REACH - 2) return height;
        Terrain.Column c = new Terrain.Column();
        Terrain.plan(layout, x, z, height - 1, generator.getSeaLevel(), c);
        if (c.kind == Terrain.Kind.BERM || c.kind == Terrain.Kind.OUTER) return Math.max(height, c.y + 1);
        return height;
    }

    // ------------------------------------------------------------------ strongholds under the basin floor

    /** Rock kept between a stronghold roof and the dug floor above it, and the lowest a piece may sink to. */
    static final int STRONGHOLD_COVER = 6, STRONGHOLD_FLOOR = -59;

    /**
     * Strongholds are kept so eyes of ender still work, but the basin floor lies far below the ground they were built
     * under. Moves a whole stronghold straight down, once, before the game stores its start, until every piece under
     * basin-dug ground has cover again (or the lowest piece reaches STRONGHOLD_FLOOR). X and Z stay, so eyes and
     * /locate point at the same place. Must run before anything reads the start's cached bounding box.
     */
    public static void sinkStronghold(Holder<Structure> holder, ChunkGenerator generator, long seed, Structure structure, StructureStart start) {
        if (!validStart(start) || generator != overworld || !(generator instanceof NoiseBasedChunkGenerator)) return;
        if (!(structure instanceof StrongholdStructure) && (holder == null || !holder.is(YggdrasilCommon.SINK_UNDER_BASIN_TAG))) return;
        int excess = 0, lowest = Integer.MAX_VALUE;
        var column = new Terrain.Column();
        for (StructurePiece piece : start.getPieces()) {
            BoundingBox box = piece.getBoundingBox();
            lowest = Math.min(lowest, box.minY());
            excess = Math.max(excess, exposure(seed, box, generator.getSeaLevel(), column));
        }
        int drop = Math.min(excess, Math.max(0, lowest - STRONGHOLD_FLOOR));
        if (drop > 0) for (StructurePiece piece : start.getPieces()) piece.move(0, -drop, 0);
    }

    /** How many blocks the box must sink to lie STRONGHOLD_COVER under every basin-dug column above it. */
    static int exposure(long seed, BoundingBox box, int sea, Terrain.Column column) {
        Basin basin = Basin.at(seed, box.getCenter().getX(), box.getCenter().getZ());
        if (!basin.reaches(box.getCenter().getX(), box.getCenter().getZ(), 160)) return 0;
        BasinLayout layout = basin.layout(seed);
        if (!layout.touchesStructureZone(box.minX(), box.minZ(), box.maxX(), box.maxZ(), 8)) return 0;
        int excess = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            // The lowest rim the game can hand the terrain plan gives the deepest cliff band.
            Terrain.plan(layout, x, z, sea + 4, sea, column);
            if (column.kind == Terrain.Kind.FLOOR || column.kind == Terrain.Kind.BAND || column.kind == Terrain.Kind.WATER)
                excess = Math.max(excess, box.maxY() - (column.y - STRONGHOLD_COVER));
        }
        return excess;
    }

    /** Boxes of stronghold portal rooms (and modded sink_under_basin pieces intersecting this chunk in 1.2+ worlds). */
    static List<BoundingBox> portalRooms(ServerLevel level, StructureManager structures, ChunkPos pos) {
        List<BoundingBox> rooms = new ArrayList<>();
        for (StructureStart start : structures.startsForStructure(pos.x(), pos.z(), s -> s instanceof StrongholdStructure))
            for (StructurePiece piece : start.getPieces())
                if (piece instanceof StrongholdPieces.PortalRoom) rooms.add(piece.getBoundingBox());
        if (ExpeditionWorldOrigin.modpack(level)) {
            int minX = pos.getMinBlockX(), maxX = pos.getMaxBlockX(), minZ = pos.getMinBlockZ(), maxZ = pos.getMaxBlockZ();
            var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            for (StructureStart start : structures.startsForStructure(pos.x(), pos.z(),
                    s -> !(s instanceof StrongholdStructure) && registry.wrapAsHolder(s).is(YggdrasilCommon.SINK_UNDER_BASIN_TAG)))
                for (StructurePiece piece : start.getPieces()) {
                    BoundingBox box = piece.getBoundingBox();
                    if (box.maxX() >= minX && box.minX() <= maxX && box.maxZ() >= minZ && box.minZ() <= maxZ) rooms.add(box);
                }
        }
        return rooms;
    }

    /**
     * Structures left alone inside a basin:
     * 1. #yggdrasil:blocked_in_basin -> always blocked.
     * 2. #yggdrasil:allowed_in_basin or #yggdrasil:sink_under_basin -> always kept.
     * 3. minecraft:* -> blocked.
     * 4. Other namespaces -> kept in pre-1.2 worlds, blocked by default in 1.2+ worlds (opt-in via allowed_in_basin).
     */
    private static boolean keep(Holder<Structure> holder) {
        return keep(holder, ExpeditionWorldOrigin.modpackOverworld());
    }

    static boolean keep(Holder<Structure> holder, boolean modpackRules) {
        if (holder.is(YggdrasilCommon.BLOCKED_IN_BASIN_TAG)) return false;
        if (holder.is(YggdrasilCommon.ALLOWED_IN_BASIN_TAG) || holder.is(YggdrasilCommon.SINK_UNDER_BASIN_TAG)) return true;
        boolean vanilla = holder.unwrapKey().map(k -> k.identifier().getNamespace().equals("minecraft")).orElse(false);
        if (vanilla) return false;
        return !modpackRules;
    }

    /** True when every placed feature in the basin biome is present in the chunk generator's feature index. */
    public static boolean allBasinFeaturesIndexed(
            List<net.minecraft.world.level.biome.FeatureSorter.StepFeatureData> featureList,
            net.minecraft.world.level.biome.BiomeGenerationSettings settings) {
        var byStep = settings.features();
        for (int step = 0; step < byStep.size(); step++) {
            var stepSet = byStep.get(step);
            if (stepSet.size() == 0) continue;
            if (step >= featureList.size()) return false;
            var mapping = featureList.get(step).indexMapping();
            for (var pf : stepSet) {
                if (mapping.applyAsInt(pf.value()) < 0) return false;
            }
        }
        return true;
    }

    /**
     * Fallback for Single Biome worlds or modpacks that remove vanilla features: places the basin biome's features
     * directly without indexing into featuresPerStep with -1, avoiding IndexOutOfBoundsException(-1) in vanilla
     * applyBiomeDecoration.
     */
    public static void placeIndexedBasinFeatures(
            WorldGenLevel region, ChunkAccess chunk, ChunkGenerator generator,
            List<net.minecraft.world.level.biome.FeatureSorter.StepFeatureData> featureList,
            net.minecraft.world.level.biome.BiomeGenerationSettings settings) {
        BlockPos origin = net.minecraft.core.SectionPos.of(chunk.getPos(), region.getMinSectionY()).origin();
        WorldgenRandom random = new WorldgenRandom(new net.minecraft.world.level.levelgen.XoroshiroRandomSource(
            net.minecraft.world.level.levelgen.RandomSupport.generateUniqueSeed()));
        long decorationSeed = random.setDecorationSeed(region.getSeed(), origin.getX(), origin.getZ());
        var placer = new net.minecraft.world.level.levelgen.placement.FeaturePlacer(region, generator);
        var byStep = settings.features();
        for (int step = 0; step < byStep.size(); step++) {
            var stepData = step < featureList.size() ? featureList.get(step) : null;
            var mapping = stepData != null ? stepData.indexMapping() : null;
            var indexed = new java.util.TreeSet<Integer>();
            var unindexed = new ArrayList<net.minecraft.world.level.levelgen.placement.PlacedFeature>();
            for (var pf : byStep.get(step)) {
                int idx = mapping != null ? mapping.applyAsInt(pf.value()) : -1;
                if (idx >= 0) indexed.add(idx);
                else unindexed.add(pf.value());
            }
            for (int idx : indexed) {
                random.setFeatureSeed(decorationSeed, idx, step);
                placer.placeWithBiomeCheck(stepData.features().get(idx), random, origin);
            }
            int base = stepData != null ? stepData.features().size() : 0;
            for (int i = 0; i < unindexed.size(); i++) {
                random.setFeatureSeed(decorationSeed, base + i, step);
                placer.placeWithBiomeCheck(unindexed.get(i), random, origin);
            }
        }
    }
}
