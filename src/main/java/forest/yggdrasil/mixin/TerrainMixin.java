package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shapes the basin after vanilla carvers have run, so the seal also covers caves and ravines they cut. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class TerrainMixin {
    @Inject(method = "applyCarvers", at = @At("RETURN"))
    private void yggdrasil$terrain(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes,
                                   StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step, CallbackInfo ci) {
        if (step == GenerationStep.Carving.AIR) Worldgen.terrain(region, random, chunk);
    }
}
