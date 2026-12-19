package forest.yggdrasil.mixin;

import forest.yggdrasil.Worldgen;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft 26.4 structure filter & stronghold sinker injected at Structure.generate RETURN. */
@Mixin(Structure.class)
abstract class StructureMixin {
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void yggdrasil$keepOut(Holder<Structure> holder, ResourceKey<Level> dimension,
                                   HolderGetter.Provider registries, ChunkGenerator generator,
                                   BiomeSource biomes, Climate.Sampler sampler, RandomState random,
                                   StructureTemplateManager templates, long seed, ChunkPos pos,
                                   LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome,
                                   CallbackInfoReturnable<StructureStart> cir) {
        if (dimension != Level.OVERWORLD) return;
        StructureStart start = cir.getReturnValue();
        Structure self = (Structure) (Object) this;
        Worldgen.sinkStronghold(holder, generator, seed, self, start);
        if (!Worldgen.allowStructure(holder, generator, seed, self, start)) {
            cir.setReturnValue(null);
        }
    }
}
