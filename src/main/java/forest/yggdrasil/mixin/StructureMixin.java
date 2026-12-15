package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drops a structure start whose pieces would reach into a basin, including ones that start outside it; sinks strongholds. */
@Mixin(Structure.class)
abstract class StructureMixin {
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void yggdrasil$keepOut(RegistryAccess access, ChunkGenerator generator, BiomeSource biomes,
                                   RandomState random, StructureTemplateManager templates, long seed, ChunkPos pos,
                                   int references, LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome,
                                   CallbackInfoReturnable<StructureStart> cir) {
        StructureStart start = cir.getReturnValue();
        Structure self = (Structure) (Object) this;
        Worldgen.sinkStronghold(access, generator, seed, self, start);
        if (!Worldgen.allowStructure(access, generator, seed, self, start)) {
            cir.setReturnValue(StructureStart.INVALID_START);
        }
    }
}
