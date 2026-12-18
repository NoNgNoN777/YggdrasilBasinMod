package forest.yggdrasil.fabric.mixin;

import forest.yggdrasil.YggdrasilCommon;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows fire to catch dry slow-burning Yggdrasil blocks (igniteOdds=0, burnOdds>0) on Fabric 1.21.1.
 * Waterlogged blocks never burn.
 */
@Mixin(FireBlock.class)
abstract class FabricFireBlockMixin {
    @Inject(method = "canBurn", at = @At("RETURN"), cancellable = true)
    private void yggdrasil$slowBurningCanBurn(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && state.is(YggdrasilCommon.SLOW_BURNING_TAG) && state.getFluidState().isEmpty()) {
            cir.setReturnValue(true);
        }
    }
}
