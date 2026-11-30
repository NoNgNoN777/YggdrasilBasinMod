package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps /locate and explorer maps from pointing at structure starts the basin filter will drop. */
@Mixin(StructureCheck.class)
abstract class StructureCheckMixin {
    @Shadow @Final private ResourceKey<Level> dimension;
    @Shadow @Final private RegistryAccess registryAccess;
    @Shadow @Final private ChunkGenerator chunkGenerator;
    @Shadow @Final private long seed;

    @Inject(method = "canCreateStructure", at = @At("HEAD"), cancellable = true)
    private void yggdrasil$basin(ChunkPos pos, Structure structure, CallbackInfoReturnable<Boolean> cir) {
        if (dimension == Level.OVERWORLD && chunkGenerator instanceof NoiseBasedChunkGenerator
            && Worldgen.blockedStart(registryAccess, seed, structure, pos)) cir.setReturnValue(false);
    }
}
