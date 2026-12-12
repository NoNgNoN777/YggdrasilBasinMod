package forest.yggdrasil.neoforge;

import forest.yggdrasil.SunLeaves;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** NeoForge 26.4 SunLeaves extension preserving vanilla oak leaves fire behavior (ignite 30 / burn 60). */
public final class NeoForgeSunLeaves extends SunLeaves {
    public NeoForgeSunLeaves(Properties properties) {
        super(properties);
    }

    @Override
    public int getIgniteOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return 30;
    }

    @Override
    public int getBurnOdds(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return 60;
    }
}
