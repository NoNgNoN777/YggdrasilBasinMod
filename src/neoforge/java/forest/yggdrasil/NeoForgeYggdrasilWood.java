package forest.yggdrasil;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import org.jetbrains.annotations.Nullable;

/** NeoForge 1.21.1 fire-resistant Yggdrasil wood blocks (ignite 0 / burn 10, never when waterlogged). */
final class NeoForgeYggdrasilWood {
    private NeoForgeYggdrasilWood() {}

    /** One block of the wood set; slabs, fences and gates burn slowly like the other Yggdrasil wood. */
    static Block build(TreeWood.Extra extra) {
        return switch (extra.name()) {
            case "yggdrasil_slab" -> new Slab(extra.properties().get());
            case "yggdrasil_fence" -> new Fence(extra.properties().get());
            case "yggdrasil_fence_gate" -> new Gate(extra.properties().get());
            default -> extra.factory().apply(extra.properties().get());
        };
    }

    static final class Slab extends SlabBlock {
        Slab(Properties properties) { super(properties); }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty() ? 10 : 0;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return 0;
        }
    }

    static final class Fence extends FenceBlock {
        Fence(Properties properties) { super(properties); }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty() ? 10 : 0;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return 0;
        }
    }

    static final class Gate extends FenceGateBlock {
        Gate(Properties properties) { super(WoodType.DARK_OAK, properties); }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty() ? 10 : 0;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return 0;
        }
    }

    static final class Pillar extends RotatedPillarBlock {
        private final @Nullable Supplier<? extends Block> stripped;

        Pillar(Properties properties, @Nullable Supplier<? extends Block> stripped) {
            super(properties);
            this.stripped = stripped;
        }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty() ? 10 : 0;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return 0;
        }

        @Override
        public @Nullable BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility itemAbility, boolean simulate) {
            if (stripped != null && itemAbility == ItemAbilities.AXE_STRIP) {
                return stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS));
            }
            return super.getToolModifiedState(state, context, itemAbility, simulate);
        }
    }

    static final class Planks extends Block {
        Planks(Properties properties) { super(properties); }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty() ? 10 : 0;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return 0;
        }
    }

    static final class Stairs extends StairBlock {
        Stairs(BlockState baseState, Properties properties) { super(baseState, properties); }

        @Override
        public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty();
        }

        @Override
        public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return state.getFluidState().isEmpty() ? 10 : 0;
        }

        @Override
        public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
            return 0;
        }
    }
}
