package forest.yggdrasil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * A fallen Yggdrasil branch in an ordinary biome: empty, or with a keeper's room. Placed by a vanilla random-spread
 * structure set, so datapacks and structure-spacing mods treat it like any other structure. Basins draw their own
 * branches (FallenBranches), so one never starts inside or beside a basin.
 */
public final class BranchStructure extends Structure {
    public static final MapCodec<BranchStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        settingsCodec(instance),
        Codec.BOOL.optionalFieldOf("inhabited", false).forGetter(s -> s.inhabited)
    ).apply(instance, BranchStructure::new));

    /** Blocks kept free between a branch and any basin's edge. */
    private static final int BASIN_MARGIN = 16;
    /** Side arms and crowns reach this far past the axis. */
    private static final int SIDE = 12;

    private final boolean inhabited;

    BranchStructure(StructureSettings settings, boolean inhabited) {
        super(settings);
        this.inhabited = inhabited;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // Cheapest tests first: most candidates are turned away before any height is asked for. No world-age gate: a
        // branch outside the basins appears in new chunks of older worlds too, where it cuts through nothing.
        ChunkGenerator generator = context.chunkGenerator();
        if (!(generator instanceof NoiseBasedChunkGenerator) || generator != Worldgen.overworld) return Optional.empty();
        long seed = context.seed();
        int cx = context.chunkPos().getMiddleBlockX(), cz = context.chunkPos().getMiddleBlockZ();
        Basin tree = Basin.nearest(seed, cx, cz);
        double yaw = Math.atan2(tree.z() - cz, tree.x() - cx) + (Noise.unit(Noise.hash(seed + 523, cx, cz)) - .5) * .7;
        long branch = Noise.hash(seed + 521, cx, cz);
        BranchShape.Frame frame = BranchShape.frame(branch, cx, cz, yaw, inhabited);
        if (nearBasin(seed, frame)) return Optional.empty();

        int[] ground = new int[BranchShape.POINTS];
        var height = context.heightAccessor();
        var random = context.randomState();
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < ground.length; i++) {
            int x = frame.sampleX(i), z = frame.sampleZ(i);
            int floor = generator.getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, height, random);
            // Water or lava above the ground, or ground under the branch below the waterline: it would fill up, or be cut off.
            if (i < BranchShape.SAMPLES && floor < generator.getSeaLevel()
                || generator.getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, height, random) != floor)
                return Optional.empty();
            ground[i] = floor - 1;
            if (i < BranchShape.SAMPLES) least = Math.min(least, ground[i]);
        }
        if (BranchShape.relief(ground) > BranchShape.MAX_RELIEF) return Optional.empty();

        BranchShape.Variant variant = null;
        for (int i : new int[] {0, BranchShape.SAMPLES / 2, BranchShape.SAMPLES - 1}) {
            Holder<Biome> biome = context.biomeSource().createUncachedResolver(random).getNoiseBiome(QuartPos.fromBlock(frame.sampleX(i)),
                QuartPos.fromBlock(ground[i] + 1), QuartPos.fromBlock(frame.sampleZ(i)));
            if (!context.validBiome().test(biome) || biome.is(YggdrasilCommon.NO_FALLEN_BRANCH)) return Optional.empty();
            if (i != BranchShape.SAMPLES / 2) continue;
            variant = variantOf(biome);
            // Beaches lie level with the water for most of their width; anywhere else such low ground is a wet edge.
            if (least < generator.getSeaLevel() && !biome.is(YggdrasilCommon.BRANCH_COASTAL)) return Optional.empty();
        }

        BranchShape shape = BranchShape.lay(frame, variant, ground);
        if (shape == null) return Optional.empty();
        if (shape.minY <= height.getMinY() || shape.maxY + 1 >= height.getMaxY() + 1) return Optional.empty();
        var data = new Data(branch, cx, cz, yaw, inhabited, variant, ground);
        return Optional.of(new GenerationStub(new BlockPos(cx, ground[BranchShape.SAMPLES / 2] + 1, cz),
            builder -> builder.addPiece(new Piece(data, shape))));
    }

    /** Which look a branch takes in this biome; the first matching tag wins. */
    static BranchShape.Variant variantOf(Holder<Biome> biome) {
        if (biome.is(YggdrasilCommon.BRANCH_SNOWY)) return BranchShape.Variant.SNOWY;
        if (biome.is(YggdrasilCommon.BRANCH_COASTAL)) return BranchShape.Variant.COASTAL;
        if (biome.is(YggdrasilCommon.BRANCH_ARID)) return BranchShape.Variant.ARID;
        if (biome.is(YggdrasilCommon.BRANCH_LUSH)) return BranchShape.Variant.LUSH;
        return BranchShape.Variant.TEMPERATE;
    }

    private static boolean nearBasin(long seed, BranchShape.Frame f) {
        int n = f.length();
        int minX = (int) Math.floor(Math.min(Math.min(f.px(0), f.px(n)), f.px(n / 2.0))) - SIDE;
        int maxX = (int) Math.ceil(Math.max(Math.max(f.px(0), f.px(n)), f.px(n / 2.0))) + SIDE;
        int minZ = (int) Math.floor(Math.min(Math.min(f.pz(0), f.pz(n)), f.pz(n / 2.0))) - SIDE;
        int maxZ = (int) Math.ceil(Math.max(Math.max(f.pz(0), f.pz(n)), f.pz(n / 2.0))) + SIDE;
        for (int gx = Math.floorDiv(minX - BASIN_MARGIN, Basin.CELL); gx <= Math.floorDiv(maxX + BASIN_MARGIN, Basin.CELL); gx++)
            for (int gz = Math.floorDiv(minZ - BASIN_MARGIN, Basin.CELL); gz <= Math.floorDiv(maxZ + BASIN_MARGIN, Basin.CELL); gz++) {
                Basin basin = Basin.cell(seed, gx, gz);
                double nx = Math.max(minX, Math.min(maxX, basin.x())), nz = Math.max(minZ, Math.min(maxZ, basin.z()));
                if (basin.reaches(nx, nz, BASIN_MARGIN)
                    && basin.layout(seed).touchesStructureZone(minX, minZ, maxX, maxZ, BASIN_MARGIN)) return true;
            }
        return false;
    }

    @Override
    public StructureType<?> type() {
        return YggdrasilCommon.branchStructure();
    }

    /** Everything a branch is built from; the same data gives the same blocks. */
    record Data(long seed, int x, int z, double yaw, boolean inhabited, BranchShape.Variant variant, int[] ground) {
        BranchShape shape() {
            return new BranchShape(BranchShape.frame(seed, x, z, yaw, inhabited), variant, ground);
        }

        void write(CompoundTag tag) {
            tag.putLong("seed", seed);
            tag.putInt("x", x);
            tag.putInt("z", z);
            tag.putDouble("yaw", yaw);
            tag.putBoolean("inhabited", inhabited);
            tag.putString("variant", variant.name());
            tag.putIntArray("ground", ground);
        }

        static Data read(CompoundTag tag) {
            var variant = BranchShape.Variant.TEMPERATE;
            for (var v : BranchShape.Variant.values()) if (v.name().equals(tag.getStringOr("variant", ""))) variant = v;
            int[] ground = tag.getIntArray("ground").orElseGet(() -> new int[0]);
            if (ground.length != BranchShape.POINTS) ground = new int[BranchShape.POINTS];
            return new Data(tag.getLongOr("seed", 0), tag.getIntOr("x", 0), tag.getIntOr("z", 0), tag.getDoubleOr("yaw", 0),
                tag.getBooleanOr("inhabited", false), variant, ground);
        }
    }

    public static final class Piece extends StructurePiece {
        private final Data data;
        /** Built once from data and only read afterwards; a branch touches some 25 chunks. */
        private volatile BranchShape shape;

        Piece(Data data, BranchShape shape) {
            super(YggdrasilCommon.branchPiece(), 0,
                new BoundingBox(shape.minX, shape.minY - 14, shape.minZ, shape.maxX, shape.maxY + 2, shape.maxZ));
            this.data = data;
            this.shape = shape;
        }

        public Piece(CompoundTag tag) {
            super(YggdrasilCommon.branchPiece(), tag);
            data = Data.read(tag);
        }

        public static StructurePieceType type() {
            return (context, tag) -> new Piece(tag);
        }

        private BranchShape shape() {
            BranchShape s = shape;
            if (s == null) shape = s = data.shape();
            return s;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            data.write(tag);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            BranchShape s = shape();
            BranchBlocks.place(level, s, chunk.x(), chunk.z(), List.of());
        }
    }
}
