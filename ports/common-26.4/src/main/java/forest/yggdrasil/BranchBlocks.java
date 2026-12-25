package forest.yggdrasil;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Turns the part of a branch plan that lies in one chunk into blocks. The plan is the same in every chunk; only what
 * settles on it (moss, snow, sand, vines, icicles) looks at the world, and only at the column it is in.
 */
final class BranchBlocks {
    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE,
        Identifier.fromNamespaceAndPath("yggdrasil", "chests/keeper_branch"));

    private BranchBlocks() {}

    /** skip holds boxes nothing may be written into, such as stronghold portal rooms. */
    static void place(WorldGenLevel level, BranchShape shape, int chunkX, int chunkZ, List<BoundingBox> skip) {
        var pos = new BlockPos.MutableBlockPos();
        List<Long> keys = shape.inChunk(chunkX, chunkZ);
        List<Long> written = new ArrayList<>(keys.size());
        for (long key : keys) {
            pos.set(BranchShape.keyX(key), BranchShape.keyY(key), BranchShape.keyZ(key));
            if (!open(level, pos, skip)) continue;
            BranchShape.Cell cell = shape.blocks.get(key);
            level.setBlock(pos, state(cell), 2);
            if (cell.kind() == BranchShape.Kind.CHEST && level.getBlockEntity(pos) instanceof ChestBlockEntity chest)
                chest.setLootTable(LOOT, Noise.hash(level.getSeed(), pos.getX(), pos.getZ()));
            written.add(key);
        }
        // Only after every block of this chunk stands: dressing goes where air is left.
        for (long key : written) dress(level, shape, key, skip);
        if (shape.frame.inhabited() && shape.keeperX >> 4 == chunkX && shape.keeperZ >> 4 == chunkZ) moveIn(level, shape);
    }

    /** The keeper arrives with the room, once: each chunk is built only once. */
    private static void moveIn(WorldGenLevel level, BranchShape shape) {
        BranchKeeper keeper = YggdrasilCommon.keeperType().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (keeper == null) return;
        var home = new BlockPos(shape.keeperX, shape.keeperY, shape.keeperZ);
        keeper.snapTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.0F, 0.0F);
        keeper.settle(shape.variant, home);
        level.addFreshEntity(keeper);
    }

    /** Player-built blocks, containers and the listed blocks stay; a branch goes around them. */
    private static boolean open(WorldGenLevel level, BlockPos pos, List<BoundingBox> skip) {
        if (level.isOutsideBuildHeight(pos)) return false;
        for (BoundingBox box : skip) if (box.isInside(pos)) return false;
        BlockState old = level.getBlockState(pos);
        return !old.hasBlockEntity() && !old.is(YggdrasilCommon.BRANCH_CANNOT_REPLACE);
    }

    private static Direction facing(BranchShape.Cell cell) {
        if (cell.faceX() != 0) return cell.faceX() > 0 ? Direction.EAST : Direction.WEST;
        return cell.faceZ() > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static BlockState state(BranchShape.Cell cell) {
        return switch (cell.kind()) {
            case BARK -> YggdrasilCommon.wood().defaultBlockState();
            case STRIPPED -> YggdrasilCommon.strippedWood().defaultBlockState();
            case AIR -> Blocks.AIR.defaultBlockState();
            case PLANKS -> YggdrasilCommon.planks().defaultBlockState();
            case LEAF -> YggdrasilCommon.leaves().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case LIGHT -> Blocks.SHROOMLIGHT.defaultBlockState();
            case DOOR_LOWER, DOOR_UPPER -> YggdrasilCommon.door().defaultBlockState()
                .setValue(DoorBlock.FACING, facing(cell))
                .setValue(DoorBlock.HALF, cell.kind() == BranchShape.Kind.DOOR_LOWER
                    ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
            case BED_FOOT, BED_HEAD -> Blocks.BED.green().defaultBlockState()
                .setValue(BedBlock.FACING, facing(cell))
                .setValue(BedBlock.PART, cell.kind() == BranchShape.Kind.BED_FOOT ? BedPart.FOOT : BedPart.HEAD);
            case STOVE -> Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, facing(cell));
            case BARREL -> Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
            case TABLE -> Blocks.CRAFTING_TABLE.defaultBlockState();
            case CHIMNEY -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            case CHEST -> Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing(cell));
        };
    }

    private static void dress(WorldGenLevel level, BranchShape shape, long key, List<BoundingBox> skip) {
        BranchShape.Cell cell = shape.blocks.get(key);
        if (cell.kind() == BranchShape.Kind.AIR) return;
        int x = BranchShape.keyX(key), y = BranchShape.keyY(key), z = BranchShape.keyZ(key);
        var pos = new BlockPos.MutableBlockPos(x, y + 1, z);
        BranchShape.Dressing top = shape.top(cell.kind(), x, y, z);
        if (top != BranchShape.Dressing.NONE && level.getBlockState(pos).isAir() && open(level, pos, skip)) {
            switch (top) {
                case SNOW -> level.setBlock(pos, Blocks.SNOW.defaultBlockState(), 2);
                case SAND -> level.setBlock(pos, Blocks.SAND.defaultBlockState(), 2);
                case MOSS -> level.setBlock(pos, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                case MUSHROOM -> {
                    // A rotten patch: mushrooms stay on podzol in daylight, on bark they would drop off.
                    level.setBlock(pos.set(x, y, z), Blocks.PODZOL.defaultBlockState(), 2);
                    level.setBlock(pos.set(x, y + 1, z), Blocks.BROWN_MUSHROOM.defaultBlockState(), 2);
                }
                default -> { }
            }
        }
        BranchShape.Dressing under = shape.under(cell.kind(), x, y, z);
        if (under == BranchShape.Dressing.NONE || !level.getBlockState(pos.set(x, y - 1, z)).isAir()
            || !open(level, pos, skip)) return;
        if (under == BranchShape.Dressing.LICHEN) {
            level.setBlock(pos, Blocks.GLOW_LICHEN.defaultBlockState()
                .setValue(MultifaceBlock.getFaceProperty(Direction.UP), true), 2);
        } else if (under == BranchShape.Dressing.VINE) {
            int length = shape.hangingLength(x, y, z);
            for (int i = 1; i <= length; i++) {
                boolean end = i == length || !level.getBlockState(pos.set(x, y - i - 1, z)).isAir();
                level.setBlock(pos.set(x, y - i, z), (end ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT)
                    .defaultBlockState().setValue(CaveVines.BERRIES, false), 2);
                if (end) break;
            }
        } else if (under == BranchShape.Dressing.ICICLE) {
            // One or two blocks, in the states the game gives icicles hung by hand: a tip, or a thicker piece above a tip.
            int length = shape.hangingLength(x, y, z);
            for (int i = 1; i <= length; i++) {
                boolean end = i == length || !level.getBlockState(pos.set(x, y - i - 1, z)).isAir();
                level.setBlock(pos.set(x, y - i, z), Blocks.ICICLE.defaultBlockState()
                    .setValue(SpeleothemBlock.TIP_DIRECTION, Direction.DOWN)
                    .setValue(SpeleothemBlock.THICKNESS, end ? SpeleothemThickness.TIP : SpeleothemThickness.FRUSTUM)
                    .setValue(BlockStateProperties.ATTACHED, i == 1), 2);
                if (end) break;
            }
        }
    }
}
