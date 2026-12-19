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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for 1.2 Modpack & Server Ready rules:
 * - S2: Heartwood wins over infinite non-concentric modded strongholds; trunk-core exclusion matches allowStructure/blockedStart
 * - S3: biome water tags parity on vanilla biomes, c: tag handling (excluding c:is_wet), and WaterRule cache separation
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

    @SafeVarargs
    private static Holder<Biome> biome(String ns, String path, TagKey<Biome>... tags) throws Exception {
        var biomes = TestWorld.registries().lookupOrThrow(Registries.BIOME);
        var ref = Holder.Reference.createStandAlone(biomes,
            ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(ns, path)));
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
    void vanillaBiomesHaveIdenticalWaterClassUnderPathAndTags() throws Exception {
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

        // Synthetic modded biomes with c: tags (must detect c:is_swamp/c:is_ocean and ignore c:is_wet)
        TagKey<Biome> cIsWet = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", "is_wet"));
        assertEquals(0, Worldgen.waterOf(biome("regions_unexplored", "bayou", YggdrasilCommon.C_IS_SWAMP), false));
        assertEquals(1, Worldgen.waterOf(biome("regions_unexplored", "bayou", YggdrasilCommon.C_IS_SWAMP), true));
        assertEquals(1, Worldgen.waterOf(biome("biomeswevegone", "lush_stacks", YggdrasilCommon.C_IS_OCEAN), true));
        assertEquals(0, Worldgen.waterOf(biome("regions_unexplored", "rainforest", cIsWet), true),
            "c:is_wet must NOT classify jungles/rainforests as water");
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

        // 1. blocked_in_basin overrides allowed_in_basin and sink_under_basin (including moddedSinkStructure!)
        var blocked = structure("dungeons_arise", "blocked_keep",
            YggdrasilCommon.BLOCKED_IN_BASIN_TAG, YggdrasilCommon.ALLOWED_IN_BASIN_TAG);
        assertFalse(Worldgen.keep(blocked, false), "blocked_in_basin must block in pre-1.2");
        assertFalse(Worldgen.keep(blocked, true), "blocked_in_basin must block in 1.2+");

        var blockedSink = structure("betterstrongholds", "blocked_stronghold",
            YggdrasilCommon.BLOCKED_IN_BASIN_TAG, YggdrasilCommon.SINK_UNDER_BASIN_TAG);
        assertFalse(Worldgen.keep(blockedSink, true), "blocked_in_basin must override sink_under_basin in keep()");
        assertFalse(Worldgen.moddedSinkStructure(null, blockedSink),
            "blocked_in_basin must override moddedSinkStructure so allowStructure/blockedStart block across the whole basin");

        // 2. allowed_in_basin always kept
        var allowed = structure("dungeons_arise", "allowed_keep", YggdrasilCommon.ALLOWED_IN_BASIN_TAG);
        assertTrue(Worldgen.keep(allowed, false), "allowed_in_basin must be kept in pre-1.2");
        assertTrue(Worldgen.keep(allowed, true), "allowed_in_basin must be kept in 1.2+");

        // 3. sink_under_basin always kept (and non-concentric modded sink uses trunk-core deferral)
        var sink = structure("betterstrongholds", "stronghold", YggdrasilCommon.SINK_UNDER_BASIN_TAG);
        assertTrue(Worldgen.keep(sink, false), "sink_under_basin must be kept in pre-1.2");
        assertTrue(Worldgen.keep(sink, true), "sink_under_basin must be kept in 1.2+");
        assertTrue(Worldgen.moddedSinkStructure(null, sink), "Non-concentric modded sink structure should defer around trunk core");

        // 3b. Finite concentric-ring modded stronghold must NOT be dropped by moddedSinkStructure (Heartwood steps aside via RiverJournal)
        Method bindValue = Holder.Reference.class.getDeclaredMethod("bindValue", Object.class);
        bindValue.setAccessible(true);
        Structure mineshaft = structures.getOrThrow(BuiltinStructures.MINESHAFT).value();
        bindValue.invoke(sink, mineshaft);
        var biomeSource = new net.minecraft.world.level.biome.FixedBiomeSource(
            TestWorld.registries().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS));
        var concentricPlacement = new net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement(
            Vec3i.ZERO, AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F,
            12345, Optional.empty(), 32, 3, 128, net.minecraft.core.HolderSet.empty());
        var setHolder = Holder.direct(new net.minecraft.world.level.levelgen.structure.StructureSet(
            List.of(net.minecraft.world.level.levelgen.structure.StructureSet.entry(sink)), concentricPlacement));
        ChunkGeneratorStructureState concentricState = ChunkGeneratorStructureState.createForFlat(
            null, 12345L, ChunkPos.ZERO, biomeSource, Stream.of(setHolder));
        Worldgen.overworldStructureState = concentricState;
        try {
            assertTrue(Worldgen.hasConcentricRingsPlacement(sink),
                "Test setup: concentricState must report concentric placement for sink holder");
            assertFalse(Worldgen.moddedSinkStructure(mineshaft, sink),
                "Concentric-ring modded stronghold must NOT be dropped by moddedSinkStructure (avoids double-suppression)");
        } finally {
            Worldgen.overworldStructureState = null;
        }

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
    void heartwoodWinsOverNonConcentricModdedStrongholdsAndExcludesTrunkCore() {
        TestWorld.registries();
        // Non-concentric placement (like YUNG's) must NOT suppress Heartwood / Canopy Walk
        var placement = new RandomSpreadStructurePlacement(
            Vec3i.ZERO, AbstractSpreadingStructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F,
            12345, Optional.empty(), 16, 4, RandomSpreadType.LINEAR);
        ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForFlat(null, 12345L, ChunkPos.ZERO, null, Stream.empty());
        var candidate = placement.getPotentialStructureChunk(12345L, 0, 0);
        assertTrue(RiverJournal.clearOfPlacement(state, placement, candidate.getMiddleBlockX(), candidate.getMiddleBlockZ(), 19),
            "Non-concentric modded stronghold placement must not suppress Heartwood/Canopy Walk");

        // Trunk-core exclusion drops modded strongholds under the trunk, keeps ones in outer basin
        BasinLayout layout = Basin.at(12345L, 0, 0).layout(12345L);
        int tx = (int) Math.round(layout.treeX), tz = (int) Math.round(layout.treeZ);
        assertTrue(Worldgen.nearTrunkCore(layout, tx, tz));
        assertTrue(Worldgen.overlapsTrunkCore(layout, new BoundingBox(tx - 10, -30, tz - 10, tx + 10, 10, tz + 10)));
        int outerX = tx + Worldgen.TRUNK_EXCLUDE_BLOCKS + 100;
        assertFalse(Worldgen.nearTrunkCore(layout, outerX, tz));
        assertFalse(Worldgen.overlapsTrunkCore(layout, new BoundingBox(outerX - 10, -30, tz - 10, outerX + 10, 10, tz + 10)));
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
