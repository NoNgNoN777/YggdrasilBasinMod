package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft 26.4 base-height hook on ChunkGenerator.getFirstFreeHeight. */
@Mixin(ChunkGenerator.class)
abstract class BaseHeightMixin {
    @Inject(method = "getFirstFreeHeight", at = @At("RETURN"), cancellable = true)
    private void yggdrasil$ridge(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random,
                                 CallbackInfoReturnable<Integer> cir) {
        int height = cir.getReturnValueI();
        int raised = Worldgen.baseHeight((ChunkGenerator) (Object) this, x, z, height);
        if (raised != height) cir.setReturnValue(raised);
    }
}
