package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Minecraft 26.4 terrain hook: replaces the 1.21.1 applyCarvers(GenerationStep.Carving) hook.
 * Runs at RETURN of NoiseBasedChunkGenerator.buildTerrain after vanilla noise, surface, and carvers finish.
 */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class TerrainMixin {
    @Inject(
        method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;Lnet/minecraft/world/level/levelgen/NoiseSettings;)Lnet/minecraft/world/level/chunk/ChunkAccess;",
        at = @At("RETURN")
    )
    private void yggdrasil$terrain(ChunkAccess chunk, Blender blender, RandomState random,
                                   StructureManager structures, WorldGenRegion region,
                                   Set<Holder<Biome>> biomes, NoiseSettings settings,
                                   CallbackInfoReturnable<ChunkAccess> cir) {
        // The region is nullable in 26.4: the terrain edits need it for the seed and the level.
        if (region == null) Worldgen.terrainWithoutRegion((NoiseBasedChunkGenerator) (Object) this, cir.getReturnValue().getPos());
        else Worldgen.terrain(region, random, cir.getReturnValue());
    }
}
