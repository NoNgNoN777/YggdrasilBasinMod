package forest.yggdrasil;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/** Minecraft 26.4 basin village structure placement using MapCodec registration. */
public final class BasinVillagePlacement extends RandomSpreadStructurePlacement {
    private static final int REGION = Basin.CELL / 16;
    public static final MapCodec<BasinVillagePlacement> CODEC = MapCodec.unit(BasinVillagePlacement::new);

    BasinVillagePlacement() {
        super(Vec3i.ZERO, AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F, 10387313,
            Optional.empty(), REGION, 0, RandomSpreadType.LINEAR);
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int cx, int cz) {
        VillageSite v = Worldgen.villageIn(seed, cx, cz);
        return v != null ? new ChunkPos(v.chunkX, v.chunkZ)
            : new ChunkPos(Math.floorDiv(cx, REGION) * REGION, Math.floorDiv(cz, REGION) * REGION);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int cx, int cz) {
        return Worldgen.villageStart(state.getLevelSeed(), cx, cz);
    }

    @Override
    public MapCodec<RandomSpreadStructurePlacement> codec() {
        @SuppressWarnings("unchecked")
        MapCodec<RandomSpreadStructurePlacement> c = (MapCodec<RandomSpreadStructurePlacement>) (MapCodec<?>) CODEC;
        return c;
    }
}
