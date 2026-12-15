package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for 1.2 Modpack & Server Ready rules:
 * - S2.5: non-concentric Stronghold placement checks
 * - S3: biome water tags parity on vanilla biomes and WaterRule cache separation
 * - S4: 6-case structure keep() policy table
 * - S6: concurrent BasinLayout cache access without exceptions or unbounded growth
 */
final class ModpackRulesTest {
    @SafeVarargs
    private static Holder<Structure> structure(String ns, String path, TagKey<Structure>... tags) throws Exception {
        var structures = TestWorld.registries().lookupOrThrow(Registries.STRUCTURE);
        var ref = Holder.Reference.createStandAlone(structures,
            ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(ns, path)));
        Method bindTags = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
        bindTags.setAccessible(true);
        bindTags.invoke(ref, List.of(tags));
        return ref;
    }

    @AfterEach
    void cleanup() {
        BasinLayout.clearWorldContext();
        BasinLayout.useWaterRule(BasinLayout.WaterRule.PATH);
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
    }

    @Test
    void vanillaBiomesHaveIdenticalWaterClassUnderPathAndTags() {
        var registries = TestWorld.registries();
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        int checked = 0;
        for (var holder : biomes.listElements().toList()) {
            if (!holder.key().identifier().getNamespace().equals("minecraft")) continue;
            int byPath = Worldgen.waterOf(holder, false);
            int byTags = Worldgen.waterOf(holder, true);
            assertEquals(byPath, byTags, "Vanilla biome changed water class under TAGS: " + holder.key().identifier());
            checked++;
        }
        assertTrue(checked >= 50, "Expected vanilla biomes in test registry, got " + checked);
        assertEquals(2, Worldgen.waterOf(biomes.getOrThrow(Biomes.OCEAN), true));
        assertEquals(1, Worldgen.waterOf(biomes.getOrThrow(Biomes.SWAMP), true));
        assertEquals(0, Worldgen.waterOf(biomes.getOrThrow(Biomes.JUNGLE), true));
        assertEquals(0, Worldgen.waterOf(biomes.getOrThrow(Biomes.LUSH_CAVES), true));
    }

    @Test
    void waterRuleSeparatesLayoutCacheAndOriginMapsCorrectly() {
        assertEquals(BasinLayout.WaterRule.PATH, ExpeditionWorldOrigin.waterRule(ExpeditionWorldOrigin.parse("1.1.0")));
        assertEquals(BasinLayout.WaterRule.TAGS, ExpeditionWorldOrigin.waterRule(ExpeditionWorldOrigin.parse("1.2.0")));
        BasinLayout.useWaterRule(BasinLayout.WaterRule.PATH);
        Basin basin = Basin.at(12345L, 0, 0);
        BasinLayout pathLayout = BasinLayout.of(12345L, basin);
        BasinLayout.useWaterRule(BasinLayout.WaterRule.TAGS);
        BasinLayout tagsLayout = BasinLayout.of(12345L, basin);
        assertNotSame(pathLayout, tagsLayout, "Switching WaterRule must not reuse cached layout from previous rule");
    }

    @Test
    void structureKeepPolicyMatchesSixCaseTable() throws Exception {
        var structures = TestWorld.registries().lookupOrThrow(Registries.STRUCTURE);

        // 1. blocked_in_basin overrides allowed_in_basin and sink_under_basin
        var blocked = structure("dungeons_arise", "blocked_keep",
            YggdrasilCommon.BLOCKED_IN_BASIN_TAG, YggdrasilCommon.ALLOWED_IN_BASIN_TAG);
        assertFalse(Worldgen.keep(blocked, false), "blocked_in_basin must block in pre-1.2");
        assertFalse(Worldgen.keep(blocked, true), "blocked_in_basin must block in 1.2+");

        // 2. allowed_in_basin always kept
        var allowed = structure("dungeons_arise", "allowed_keep", YggdrasilCommon.ALLOWED_IN_BASIN_TAG);
        assertTrue(Worldgen.keep(allowed, false), "allowed_in_basin must be kept in pre-1.2");
        assertTrue(Worldgen.keep(allowed, true), "allowed_in_basin must be kept in 1.2+");

        // 3. sink_under_basin always kept
        var sink = structure("betterstrongholds", "stronghold", YggdrasilCommon.SINK_UNDER_BASIN_TAG);
        assertTrue(Worldgen.keep(sink, false), "sink_under_basin must be kept in pre-1.2");
        assertTrue(Worldgen.keep(sink, true), "sink_under_basin must be kept in 1.2+");

        // 4. Vanilla structure without allow tag -> blocked in both
        Holder<Structure> village = structures.getOrThrow(BuiltinStructures.VILLAGE_PLAINS);
        assertFalse(Worldgen.keep(village, false), "Vanilla village must be blocked in pre-1.2");
        assertFalse(Worldgen.keep(village, true), "Vanilla village must be blocked in 1.2+");

        // 5 & 6. Untagged modded structure -> kept in pre-1.2, blocked by default in 1.2+
        var modded = structure("dungeons_arise", "foundry");
        assertTrue(Worldgen.keep(modded, false), "Modded structure must be kept in pre-1.2 worlds");
        assertFalse(Worldgen.keep(modded, true), "Modded structure must be blocked by default in 1.2+ worlds");
    }

    @Test
    void nonConcentricPlacementCheckDetectsNearbyStructureChunk() {
        TestWorld.registries();
        var placement = new RandomSpreadStructurePlacement(
            Vec3i.ZERO, AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F,
            12345, Optional.empty(), 16, 4, RandomSpreadType.LINEAR);
        ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForFlat(null, 12345L, ChunkPos.ZERO, null, Stream.empty());
        var candidate = placement.getPotentialStructureChunk(12345L, 0, 0);
        assertFalse(RiverJournal.clearOfPlacement(state, placement, candidate.getMiddleBlockX(), candidate.getMiddleBlockZ(), 2),
            "Should report not clear directly on top of a placement chunk");
        var sparse = new RandomSpreadStructurePlacement(
            Vec3i.ZERO, AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F,
            54321, Optional.empty(), 1000, 500, RandomSpreadType.LINEAR);
        var sparseChunk = sparse.getPotentialStructureChunk(12345L, 0, 0);
        int farX = (sparseChunk.x() + 500) << 4;
        int farZ = (sparseChunk.z() + 500) << 4;
        assertTrue(RiverJournal.clearOfPlacement(state, sparse, farX, farZ, 2),
            "Should report clear when no placement chunk lies within radius");
    }

    @Test
    void concurrentBasinLayoutCacheAccessIsThreadSafeAndBounded() throws Exception {
        BasinLayout.clearWorldContext();
        long seed = 987654321L;
        List<Basin> basins = new ArrayList<>();
        for (int gx = -3; gx <= 3; gx++) {
            for (int gz = -3; gz <= 3; gz++) {
                basins.add(Basin.cell(seed, gx, gz));
            }
        }
        Map<Basin, Integer> expected = new HashMap<>();
        for (Basin b : basins) {
            BasinLayout l = BasinLayout.of(seed, b);
            expected.put(b, Objects.hash(l.type, l.center, l.waterY, Math.round(l.treeX), Math.round(l.treeZ)));
        }
        BasinLayout.clearWorldContext();

        ExecutorService pool = Executors.newFixedThreadPool(16);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 16; t++) {
                final int threadId = t;
                futures.add(pool.submit(() -> {
                    Random rng = new Random(seed + threadId * 31L);
                    for (int i = 0; i < 60; i++) {
                        Basin b = basins.get(rng.nextInt(basins.size()));
                        BasinLayout l = BasinLayout.of(seed, b);
                        int sig = Objects.hash(l.type, l.center, l.waterY, Math.round(l.treeX), Math.round(l.treeZ));
                        assertEquals(expected.get(b), sig);
                    }
                }));
            }
            for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertTrue(BasinLayout.cacheSize() <= BasinLayout.MAX_CACHE_ENTRIES,
            "Cache size exceeded bound: " + BasinLayout.cacheSize());
    }
}
