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
import org.spongepowered.asm.mixin.injection.Redirect;

/** Drops a structure start whose pieces would reach into a basin, including ones that start outside it; sinks strongholds. */
@Mixin(ChunkGenerator.class)
abstract class StructureMixin {
    @Redirect(method = "tryGenerateStructure", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/levelgen/structure/Structure;generate(Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;JLnet/minecraft/world/level/ChunkPos;ILnet/minecraft/world/level/LevelHeightAccessor;Ljava/util/function/Predicate;)Lnet/minecraft/world/level/levelgen/structure/StructureStart;"))
    private StructureStart yggdrasil$keepOut(Structure structure, RegistryAccess access, ChunkGenerator generator, BiomeSource biomes,
                                             RandomState random, StructureTemplateManager templates, long seed, ChunkPos pos,
                                             int references, LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome) {
        StructureStart start = structure.generate(access, generator, biomes, random, templates, seed, pos, references, height, validBiome);
        Worldgen.sinkStronghold(generator, seed, structure, start);
        return Worldgen.allowStructure(access, generator, seed, structure, start) ? start : StructureStart.INVALID_START;
    }
}
