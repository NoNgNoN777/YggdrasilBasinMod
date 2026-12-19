package forest.yggdrasil.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import forest.yggdrasil.Worldgen;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
abstract class DecorationMixin {
    @Shadow
    private Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep;

    @Shadow
    private Function<Holder<Biome>, BiomeGenerationSettings> generationSettingsGetter;

    @Unique
    private static final ThreadLocal<Holder<Biome>> YGGDRASIL$FALLBACK_BASIN = new ThreadLocal<>();

    /**
     * Vanilla keeps only biomes its biome source can produce. The basin biome is painted over the terrain later, so it
     * was dropped here and none of its grass or flowers were ever placed. Put it back after the filter when every basin
     * feature is indexed in featuresPerStep; otherwise defer to a safe fallback that places only indexed features (e.g.
     * Single Biome worlds or modpacks that strip vanilla features).
     */
    @WrapOperation(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Ljava/util/Set;retainAll(Ljava/util/Collection;)Z"))
    private boolean yggdrasil$keepBasin(Set<Holder<Biome>> biomes, Collection<?> possible, Operation<Boolean> original) {
        Holder<Biome> basin = null;
        for (Holder<Biome> biome : biomes) if (biome.is(Worldgen.BIOME)) basin = biome;
        boolean changed = original.call(biomes, possible);
        if (basin != null) {
            if (Worldgen.allBasinFeaturesIndexed(this.featuresPerStep.get(), this.generationSettingsGetter.apply(basin))) {
                biomes.add(basin);
                YGGDRASIL$FALLBACK_BASIN.remove();
            } else {
                YGGDRASIL$FALLBACK_BASIN.set(basin);
            }
        } else {
            YGGDRASIL$FALLBACK_BASIN.remove();
        }
        return changed;
    }

    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void yggdrasil$tree(WorldGenLevel region, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        Holder<Biome> fallback = YGGDRASIL$FALLBACK_BASIN.get();
        if (fallback != null) {
            YGGDRASIL$FALLBACK_BASIN.remove();
            Worldgen.placeIndexedBasinFeatures(region, chunk, (ChunkGenerator) (Object) this,
                this.featuresPerStep.get(), this.generationSettingsGetter.apply(fallback));
        }
        Worldgen.decorate(region, chunk, structures);
    }
}
