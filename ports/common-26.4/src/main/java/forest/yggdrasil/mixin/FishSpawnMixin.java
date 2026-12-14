package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Surface fish only spawn between sea level and 13 blocks below it, but the water of a basin lies far under that, so
 * the salmon the basin biome lists would never appear. Inside the basin biome any water near its floor will do.
 */
@Mixin(WaterAnimal.class)
abstract class FishSpawnMixin {
    @Inject(method = "checkSurfaceWaterAnimalSpawnRules", at = @At("RETURN"), cancellable = true)
    private static void yggdrasil$basinFish(EntityType<? extends WaterAnimal> type, LevelAccessor level,
            EntitySpawnReason reason, BlockPos pos, RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && pos.getY() > 0 && pos.getY() < 40
                && level.getFluidState(pos).is(FluidTags.WATER) && level.getBiome(pos).is(Worldgen.BIOME)) {
            cir.setReturnValue(true);
        }
    }
}
