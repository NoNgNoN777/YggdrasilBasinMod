package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * Steps S3, S6, S8 automated checks on MC 26.4:
 * - HeartwoodPlan chunk-order independence (forward vs reversed chunk iteration produces identical state map)
 * - Per-chunk lookup latency well under 10 ms (S8 budget)
 * - Cache cleanup via Heartwood.clearCache()
 * - Zero dark standing spots & 3 key chests on sampled basins
 */
class HeartwoodTest {
    @Test
    void chunkOrderIndependenceAndPerformanceWithinBudget() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(12345L, (x, z) -> 0);
        try {
            BasinLayout layout = Basin.cell(12345L, 0, 0).layout(12345L);
            TreeShape tree = layout.tree();

            long t0 = System.nanoTime();
            HeartwoodPlan plan = new HeartwoodPlan(layout, tree, null);
            long planMs = (System.nanoTime() - t0) / 1_000_000L;

            assertEquals(0, plan.darkStandingPositions, "S2: 0 dark standing positions");
            long keyChests = plan.features.stream().filter(f -> f.kind() == HeartwoodPlan.Kind.CHEST_KEY).count();
            assertEquals(3, keyChests, "Every tree must have 3 key chests");
            assertFalse(plan.soulSandPositions.isEmpty(), "Must have soul_sand lift base(s)");

            // Forward vs reversed chunk iteration must yield identical world block maps
            List<Long> keys = new ArrayList<>(plan.touchedChunkKeys());
            Collections.sort(keys);
            Map<Long, Long> forward = applyOrder(plan, keys);
            Collections.reverse(keys);
            Map<Long, Long> reversed = applyOrder(plan, keys);
            assertEquals(forward, reversed, "Forward and reversed chunk order must place identical blocks");

            // Measure per-chunk edit iteration latency (S8 target: median < 10 ms)
            List<Long> chunkUs = new ArrayList<>(keys.size());
            long checksum = 0;
            for (long k : keys) {
                int cx = (int) (k >> 32), cz = (int) k;
                long cs = System.nanoTime();
                long[] edits = plan.editsInChunk(cx, cz);
                for (long e : edits) checksum ^= e;
                chunkUs.add((System.nanoTime() - cs) / 1_000L);
            }
            Collections.sort(chunkUs);
            long p50Us = chunkUs.get(chunkUs.size() / 2);
            assertTrue(checksum != 0);
            assertTrue(p50Us < 10_000L, "Median per-chunk Heartwood overhead must be < 10 ms, was " + p50Us + " us");
            assertTrue(planMs < 500L, "Plan construction should stay fast, was " + planMs + " ms");
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
            assertEquals(0, Heartwood.cacheSize());
        }
    }

    private static Map<Long, Long> applyOrder(HeartwoodPlan plan, List<Long> chunkKeys) {
        Map<Long, Long> world = new HashMap<>(plan.totalEdits * 2);
        for (long k : chunkKeys) {
            int cx = (int) (k >> 32), cz = (int) k;
            int x0 = cx << 4, z0 = cz << 4;
            for (long e : plan.editsInChunk(cx, cz)) {
                int x = x0 + HeartwoodPlan.editLocalX(e);
                int y = HeartwoodPlan.editY(e);
                int z = z0 + HeartwoodPlan.editLocalZ(e);
                long posKey = (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | ((long) (y + 1024) & 0xFFFL);
                world.put(posKey, e);
            }
        }
        return world;
    }
}
