package forest.yggdrasil;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/**
 * One candidate per basin region (768 chunks, the 12,288 blocks of a basin cell): the start chunk the basin plan
 * chose. It extends random spread because /locate only walks that kind of placement. Regions without a village answer
 * "not a placement chunk" for every chunk; the corner chunk returned to /locate there is rejected by the structure
 * filters (Worldgen.villageStart).
 */
public final class BasinVillagePlacement extends RandomSpreadStructurePlacement {
    private static final int REGION = Basin.CELL / 16;
    public static final MapCodec<BasinVillagePlacement> CODEC = MapCodec.unit(BasinVillagePlacement::new);

    BasinVillagePlacement() {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, 1.0F, 10387313, Optional.empty(), REGION, 0, RandomSpreadType.LINEAR);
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
    public StructurePlacementType<?> type() {
        return YggdrasilCommon.villagePlacement();
    }
}
