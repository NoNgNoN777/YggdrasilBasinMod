package forest.yggdrasil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** NeoForge-specific flammability hooks (IBlockExtension) for Yggdrasil leaves. */
final class NeoForgeSunLeaves extends SunLeaves {
    NeoForgeSunLeaves(Properties properties) { super(properties); }

    // Burns like oak leaves; a custom block is not in the vanilla fire table.
    @Override
    public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) { return true; }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) { return 60; }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) { return 30; }
}
