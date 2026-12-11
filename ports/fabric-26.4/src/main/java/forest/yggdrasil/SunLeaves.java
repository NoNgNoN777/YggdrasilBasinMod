package forest.yggdrasil;

import java.util.Optional;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Minecraft 26.4 leaves block: lets skylight pass through dry leaves. */
public class SunLeaves extends LeavesBlock {
    public SunLeaves(Properties properties) { super(Optional.empty(), properties); }

    @Override
    protected int getLightDampening(BlockState state) {
        return state.getFluidState().isEmpty() ? 0 : super.getLightDampening(state);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return state.getFluidState().isEmpty();
    }
}
