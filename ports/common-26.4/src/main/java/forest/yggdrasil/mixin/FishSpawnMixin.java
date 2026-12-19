package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Surface fish only spawn between sea level and 13 blocks below it, but the water of a basin lies far under that, so
 * the salmon the basin biome lists would never appear. Inside the basin biome they may spawn in still water at least two
 * deep, up to the highest basin water level: ponds, lakes and harbours, not waterfalls or the bubble lifts of a tree.
 */
@Mixin(WaterAnimal.class)
abstract class FishSpawnMixin {
    /** Highest water surface a basin can have (BasinLayout.waterY is 4 to 6). */
    @Unique
    private static final int YGGDRASIL$TOP_WATER = 6;

    @Inject(method = "checkSurfaceWaterAnimalSpawnRules", at = @At("RETURN"), cancellable = true)
    private static void yggdrasil$basinFish(EntityType<? extends WaterAnimal> type, LevelAccessor level,
            EntitySpawnReason reason, BlockPos pos, RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && pos.getY() >= 2 && pos.getY() <= YGGDRASIL$TOP_WATER
                && (level.canSeeSky(pos) || level.getBrightness(LightLayer.SKY, pos) >= 12)
                && level.getBlockState(pos).is(Blocks.WATER) && level.getFluidState(pos).isSource()
                && level.getFluidState(pos.below()).is(FluidTags.WATER) && level.getBiome(pos).is(Worldgen.BIOME)) {
            cir.setReturnValue(true);
        }
    }
}
