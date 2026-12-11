package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.ChunkPos;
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

/** Minecraft 26.4 structure check filter (keeps /locate and explorer maps aligned with StructureMixin). */
@Mixin(StructureCheck.class)
abstract class StructureCheckMixin {
    @Shadow @Final private HolderGetter.Provider registryAccess;
    @Shadow @Final private ChunkGenerator chunkGenerator;
    @Shadow @Final private long seed;

    @Inject(method = "canCreateStructure", at = @At("HEAD"), cancellable = true)
    private void yggdrasil$basin(ChunkPos pos, Structure structure, CallbackInfoReturnable<Boolean> cir) {
        if (chunkGenerator instanceof NoiseBasedChunkGenerator && Worldgen.isOverworldGenerator(chunkGenerator)
            && Worldgen.blockedStart(registryAccess, seed, structure, pos)) {
            cir.setReturnValue(false);
        }
    }
}
