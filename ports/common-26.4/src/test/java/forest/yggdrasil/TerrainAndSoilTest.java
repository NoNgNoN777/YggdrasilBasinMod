package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import org.junit.jupiter.api.Test;

/**
 * Regression tests for MC 26.4 worldgen invariants:
 * 1. BlockTags.DIRT no longer includes grass_block in 26.4, so Worldgen.isSoil must match both.
 * 2. ChunkTerrainBuilder writes sections directly without updating stale WORLD_SURFACE_WG heightmaps;
 *    re-priming WORLD_SURFACE_WG and OCEAN_FLOOR_WG before carving recovers the true surface height.
 */
final class TerrainAndSoilTest {
    @Test
    void soilHelperAcceptsGrassAndDirtBlocks() {
        TestWorld.registries();
        assertTrue(Worldgen.isSoil(Blocks.GRASS_BLOCK.defaultBlockState()));
        assertTrue(Worldgen.isSoil(Blocks.DIRT.defaultBlockState()));
        assertTrue(Worldgen.isSoil(Blocks.COARSE_DIRT.defaultBlockState()));
        assertTrue(Worldgen.isSoil(Blocks.ROOTED_DIRT.defaultBlockState()));
        assertFalse(Worldgen.isSoil(Blocks.STONE.defaultBlockState()));
        assertFalse(Worldgen.isSoil(Blocks.AIR.defaultBlockState()));
    }

    @Test
    void primingRecoversTrueHeightFromStaleUnprimedHeightmap() {
        var registries = TestWorld.registries();
        LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);
        ProtoChunk chunk = new ProtoChunk(
            new ChunkPos(0, 0),
            UpgradeData.EMPTY,
            height,
            net.minecraft.world.level.chunk.PalettedContainerFactory.create(registries),
            null
        );

        // Simulate a chunk touched at STRUCTURE_STARTS: empty WORLD_SURFACE_WG / OCEAN_FLOOR_WG already exist.
        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);

        // Simulate ChunkTerrainBuilder.fillChunk writing directly to LevelChunkSection (no heightmap update).
        for (int y = -64; y <= 63; y++) {
            var section = chunk.getSection(chunk.getSectionIndex(y));
            var state = y < 63 ? Blocks.STONE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            section.setBlockState(0, y & 15, 0, state, false);
        }
        // Water above stone at (1, 63, 0) to verify OCEAN_FLOOR_WG vs WORLD_SURFACE_WG.
        chunk.getSection(chunk.getSectionIndex(60)).setBlockState(1, 60 & 15, 0, Blocks.STONE.defaultBlockState(), false);
        chunk.getSection(chunk.getSectionIndex(62)).setBlockState(1, 62 & 15, 0, Blocks.WATER.defaultBlockState(), false);

        // Before re-priming, the stale heightmap returns minY - 1 (-65) — this caused uncarved 16x16 pillars.
        assertEquals(-65, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, 0, 0));

        // After re-priming (as Worldgen.terrain now does), both heightmaps report true terrain heights.
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
        assertEquals(63, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, 0, 0));
        assertEquals(62, chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, 1, 0));
        assertEquals(60, chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, 1, 0));
    }

    @Test
    void singleBiomeFeatureIndexGuardDetectsUnindexedBasinFeatures() {
        var registries = TestWorld.registries();
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        var desert = biomes.getOrThrow(Biomes.DESERT);
        var forest = biomes.getOrThrow(Biomes.FOREST);

        // Single-biome Desert world: forest's vegetation features are absent from featuresPerStep (mapping -> -1).
        var singleBiomeSteps = FeatureSorter.buildFeaturesPerStep(
            List.of(desert),
            b -> b.value().getGenerationSettings().features(),
            true
        );
        assertFalse(
            Worldgen.allBasinFeaturesIndexed(singleBiomeSteps, forest.value().getGenerationSettings()),
            "Single-biome Desert feature index must detect missing basin/forest features so DecorationMixin takes the safe fallback"
        );

        // Multi-biome world containing the biome's features: all features are indexed and the vanilla fast path applies.
        var fullSteps = FeatureSorter.buildFeaturesPerStep(
            List.of(desert, forest),
            b -> b.value().getGenerationSettings().features(),
            true
        );
        assertTrue(
            Worldgen.allBasinFeaturesIndexed(fullSteps, forest.value().getGenerationSettings()),
            "When all features are present in featuresPerStep, DecorationMixin should use the standard vanilla path"
        );
    }
}
