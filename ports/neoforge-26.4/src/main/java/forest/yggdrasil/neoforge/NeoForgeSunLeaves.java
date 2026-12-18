package forest.yggdrasil.neoforge;

import forest.yggdrasil.SunLeaves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** NeoForge 26.4 SunLeaves: slow-burning (ignite 0 / burn 20), never flammable when waterlogged. */
public final class NeoForgeSunLeaves extends SunLeaves {
    public NeoForgeSunLeaves(Properties properties) {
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
        return state.getFluidState().isEmpty() ? 20 : 0;
    }
}
