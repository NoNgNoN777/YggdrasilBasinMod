package forest.yggdrasil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** NeoForge 1.21.1 flammability hooks (IBlockExtension) for Yggdrasil leaves: slow-burning (0 / 20), never when waterlogged. */
final class NeoForgeSunLeaves extends SunLeaves {
    NeoForgeSunLeaves(Properties properties) { super(properties); }

    @Override
    public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getFluidState().isEmpty();
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getFluidState().isEmpty() ? 20 : 0;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 0;
    }
}
