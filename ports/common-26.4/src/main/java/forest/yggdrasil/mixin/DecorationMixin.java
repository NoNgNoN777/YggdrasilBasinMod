package forest.yggdrasil.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import forest.yggdrasil.Worldgen;
import java.util.Collection;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
abstract class DecorationMixin {
    /**
     * Vanilla keeps only biomes its biome source can produce. The basin biome is painted over the terrain later, so it
     * was dropped here and none of its grass or flowers were ever placed. Put it back after the filter.
     */
    @WrapOperation(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Ljava/util/Set;retainAll(Ljava/util/Collection;)Z"))
    private boolean yggdrasil$keepBasin(Set<Holder<Biome>> biomes, Collection<?> possible, Operation<Boolean> original) {
        Holder<Biome> basin = null;
        for (Holder<Biome> biome : biomes) if (biome.is(Worldgen.BIOME)) basin = biome;
        boolean changed = original.call(biomes, possible);
        if (basin != null) biomes.add(basin);
        return changed;
    }

    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void yggdrasil$tree(WorldGenLevel region, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        Worldgen.decorate(region, chunk, structures);
    }
}
