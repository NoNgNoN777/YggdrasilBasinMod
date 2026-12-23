package forest.yggdrasil.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * NeoForge 26.4 Yggdrasil wood block classes: igniteOdds=0 (fire cannot spread), burnOdds=10 (burns slowly when lit).
 * Waterlogged blocks (e.g. waterlogged stairs) are never flammable.
 * Axe stripping is registered via data/neoforge/data_maps/block/transformables.json.
 */
final class NeoForgeYggdrasilWood {
    private static final int BURN_ODDS = 10;

    private NeoForgeYggdrasilWood() {}

    /** One block of the wood set; slabs, fences and gates burn slowly like the other Yggdrasil wood. */
    static Block build(forest.yggdrasil.TreeWood.Extra extra, BlockBehaviour.Properties properties) {
        return switch (extra.name()) {
            case "yggdrasil_slab" -> new Slab(properties);
            case "yggdrasil_fence" -> new Fence(properties);
            case "yggdrasil_fence_gate" -> new Gate(properties);
            default -> extra.factory().apply(properties);
        };
    }

    static final class Slab extends net.minecraft.world.level.block.SlabBlock {
        Slab(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return 0;
        }

        @Override
        public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty() ? BURN_ODDS : 0;
        }
    }

    static final class Fence extends net.minecraft.world.level.block.FenceBlock {
        Fence(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return 0;
        }

        @Override
        public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty() ? BURN_ODDS : 0;
        }
    }

    static final class Gate extends net.minecraft.world.level.block.FenceGateBlock {
        Gate(BlockBehaviour.Properties properties) {
            super(net.minecraft.world.level.block.state.properties.WoodType.DARK_OAK, properties);
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return 0;
        }

        @Override
        public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty() ? BURN_ODDS : 0;
        }
    }

    static final class Pillar extends RotatedPillarBlock {
        Pillar(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return 0;
        }

        @Override
        public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty() ? BURN_ODDS : 0;
        }
    }

    static final class Planks extends Block {
        Planks(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return 0;
        }

        @Override
        public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty() ? BURN_ODDS : 0;
        }
    }

    static final class Stairs extends StairBlock {
        Stairs(BlockState baseState, BlockBehaviour.Properties properties) {
            super(baseState, properties);
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return 0;
        }

        @Override
        public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
            return state.getFluidState().isEmpty() ? BURN_ODDS : 0;
        }
    }
}
