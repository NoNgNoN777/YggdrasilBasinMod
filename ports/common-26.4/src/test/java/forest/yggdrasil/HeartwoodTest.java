package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.MessageDigest;
import java.util.*;
import org.junit.jupiter.api.Test;

/**
 * Automated JUnit suite for Heartwood 1.1 (Steps S1-S8):
 * - Chunk-order independence (forward vs reversed) & per-chunk latency (< 10 ms)
 * - Full step-by-step (+/-1 Y) walkability for both Lookout (iron door + jamb button) and Core Lift (wood door) modes
 * - 0 dark standing positions, 0 water leaks, 3 key chests reachable without secret rooms
 * - Fire-safety spacing between flammable decorations (>= 4 horiz or >= 7 vert)
 * - Determinism (identical SHA-256 on repeat) & negative walkability test (blocking vault must fail)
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

            List<Long> keys = new ArrayList<>(plan.touchedChunkKeys());
            Collections.sort(keys);
            Map<Long, Long> forward = applyOrder(plan, keys);
            Collections.reverse(keys);
            Map<Long, Long> reversed = applyOrder(plan, keys);
            assertEquals(forward, reversed, "Forward and reversed chunk order must place identical blocks");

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

    @Test
    void lookoutAndCoreLiftModesReachVaultAndThreeKeysWithZeroLeaks() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(12345L, (x, z) -> 0);
        try {
            BasinLayout layout = Basin.cell(12345L, 0, 0).layout(12345L);
            TreeShape tree = layout.tree();

            // Mode 1: With Canopy Walk Lookout (test both min height +100 and max height +108)
            for (int hOff : new int[]{100, 108}) {
                double ang = layout.treeAngle + 1.1;
                int lx = (int) Math.round(layout.treeX + 26 * Math.cos(ang));
                int lz = (int) Math.round(layout.treeZ + 26 * Math.sin(ang));
                int ex = (int) Math.round(layout.treeX + 58 * Math.cos(ang + 1.5));
                int ez = (int) Math.round(layout.treeZ + 58 * Math.sin(ang + 1.5));
                HeartwoodPlan.Lookout lo = new HeartwoodPlan.Lookout(lx, tree.baseY + hOff, lz, ex, ez);
                HeartwoodPlan plan = new HeartwoodPlan(layout, tree, lo);

                assertEquals(0, plan.darkStandingPositions, "0 dark spots at lookout +" + hOff);
                assertEquals(0, countWaterLeaks(plan), "0 water leaks at lookout +" + hOff);
                assertFalse(plan.isCanopyOpening(lx, tree.baseY + hOff, lz), "Canopy opening must never cut platform floor");
                assertEquals(HeartwoodPlan.Kind.IRON_DOOR_LOWER, plan.blockAt(plan.rootDoorX, plan.rootDoorY, plan.rootDoorZ),
                    "Lookout mode must use iron root door");
                assertTrue(hasButtonOnAdjacentDoorJamb(plan), "Stone button must mount directly on door jamb adjacent to iron door");
                assertTrue(verifyWalkable(plan, null), "Lookout +" + hOff + " must reach Vault + 3 key chests");
            }

            // Mode 2: Without Lookout (Core Lift + wood root door)
            HeartwoodPlan noLookout = new HeartwoodPlan(layout, tree, null);
            assertEquals(0, noLookout.darkStandingPositions);
            assertEquals(0, countWaterLeaks(noLookout));
            assertEquals(HeartwoodPlan.Kind.WOOD_DOOR_LOWER, noLookout.blockAt(noLookout.rootDoorX, noLookout.rootDoorY, noLookout.rootDoorZ),
                "No-lookout mode must use wooden root door");
            assertEquals(2, noLookout.soulSandPositions.size(), "No-lookout mode must have both Root Lift and Core Lift");
            assertTrue(verifyWalkable(noLookout, null), "Core Lift mode must reach Vault + 3 key chests");
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
        }
    }

    @Test
    void flammableDecorationsRespectFireSafetySpacing() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(42L, (x, z) -> 0);
        try {
            for (int gx = -1; gx <= 1; gx++) {
                BasinLayout layout = Basin.cell(42L, gx, 0).layout(42L);
                HeartwoodPlan plan = new HeartwoodPlan(layout, layout.tree(), null);
                List<int[]> flammables = new ArrayList<>();
                for (long key : plan.touchedChunkKeys()) {
                    int cx = (int) (key >> 32), cz = (int) key;
                    int x0 = cx << 4, z0 = cz << 4;
                    for (long e : plan.editsInChunk(cx, cz)) {
                        HeartwoodPlan.Kind k = HeartwoodPlan.editKind(e);
                        if (k == HeartwoodPlan.Kind.BOOKSHELF || k == HeartwoodPlan.Kind.HANGING_ROOTS
                            || k == HeartwoodPlan.Kind.LECTERN) {
                            flammables.add(new int[]{x0 + HeartwoodPlan.editLocalX(e), HeartwoodPlan.editY(e), z0 + HeartwoodPlan.editLocalZ(e)});
                        }
                    }
                }
                for (int i = 0; i < flammables.size(); i++) {
                    for (int j = i + 1; j < flammables.size(); j++) {
                        int[] a = flammables.get(i), b = flammables.get(j);
                        int hDist = Math.max(Math.abs(a[0] - b[0]), Math.abs(a[2] - b[2]));
                        int vDist = Math.abs(a[1] - b[1]);
                        assertTrue(hDist >= 4 || vDist >= 7,
                            "Flammable decorations too close: " + Arrays.toString(a) + " and " + Arrays.toString(b));
                    }
                }
            }
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
        }
    }

    @Test
    void determinismAndNegativeWalkabilityDetection() throws Exception {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(9876L, (x, z) -> 0);
        try {
            BasinLayout layout = Basin.cell(9876L, 0, 0).layout(9876L);
            TreeShape tree = layout.tree();
            HeartwoodPlan p1 = new HeartwoodPlan(layout, tree, null);
            HeartwoodPlan p2 = new HeartwoodPlan(layout, tree, null);
            assertEquals(digest(p1), digest(p2), "Repeated HeartwoodPlan on same seed/cell must be bit-identical");

            // Negative test (Plan Section 8 #10): intentionally blocking the Vault must cause walkability to FAIL
            Set<Long> blocked = new HashSet<>();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = -1; dy <= 2; dy++) {
                        blocked.add(packPos(p1.vaultX + dx, p1.vaultY + dy, p1.vaultZ + dz));
                    }
                }
            }
            assertFalse(verifyWalkable(p1, blocked), "Blocking the Vault must fail walkability check");
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
        }
    }

    private static boolean hasButtonOnAdjacentDoorJamb(HeartwoodPlan plan) {
        int dx = plan.rootDoorX, dy = plan.rootDoorY + 1, dz = plan.rootDoorZ;
        // Look for a STONE_BUTTON whose attached wall block (opposite its facing) is orthogonally adjacent to the iron door
        for (int ox = -2; ox <= 2; ox++) {
            for (int oz = -2; oz <= 2; oz++) {
                int bx = dx + ox, bz = dz + oz;
                long e = plan.editAt(bx, dy, bz);
                if (e == -1L || HeartwoodPlan.editKind(e) != HeartwoodPlan.Kind.STONE_BUTTON) continue;
                int facing = HeartwoodPlan.editMeta(e) & 3;
                int opp = (facing + 2) & 3;
                int jambX = bx + HeartwoodPlan.DX[opp];
                int jambZ = bz + HeartwoodPlan.DZ[opp];
                int manhattanToDoor = Math.abs(jambX - dx) + Math.abs(jambZ - dz);
                if (manhattanToDoor == 1 && plan.blockAt(jambX, dy, jambZ) == HeartwoodPlan.Kind.WALL_BARK) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int countWaterLeaks(HeartwoodPlan plan) {
        Map<Long, HeartwoodPlan.Kind> grid = indexPlan(plan);
        int leaks = 0;
        for (var e : grid.entrySet()) {
            if (e.getValue() != HeartwoodPlan.Kind.BUBBLE_COLUMN) continue;
            long pk = e.getKey();
            int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
            for (int d = 0; d < 4; d++) {
                if (grid.get(packPos(x + HeartwoodPlan.DX[d], y, z + HeartwoodPlan.DZ[d])) == HeartwoodPlan.Kind.AIR) {
                    leaks++;
                }
            }
        }
        return leaks;
    }

    private static boolean verifyWalkable(HeartwoodPlan plan, Set<Long> blocked) {
        Map<Long, HeartwoodPlan.Kind> grid = indexPlan(plan);
        Set<Long> visited = new HashSet<>(16384);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int sx = plan.startX + dx, sy = plan.startY, sz = plan.startZ + dz;
                if (isPassable(grid, sx, sy, sz, blocked) && isPassable(grid, sx, sy + 1, sz, blocked)) {
                    if (visited.add(packPos(sx, sy, sz))) q.add(new int[]{sx, sy, sz});
                }
            }
        }
        while (!q.isEmpty()) {
            int[] cur = q.poll();
            int x = cur[0], y = cur[1], z = cur[2];
            if (grid.get(packPos(x, y, z)) == HeartwoodPlan.Kind.BUBBLE_COLUMN) {
                if (isPassable(grid, x, y + 1, z, blocked) && visited.add(packPos(x, y + 1, z))) {
                    q.add(new int[]{x, y + 1, z});
                }
            }
            for (int d = 0; d < 4; d++) {
                int nx = x + HeartwoodPlan.DX[d], nz = z + HeartwoodPlan.DZ[d];
                for (int dy : new int[]{0, 1, -1}) {
                    int ny = y + dy;
                    if (!isPassable(grid, nx, ny, nz, blocked) || !isPassable(grid, nx, ny + 1, nz, blocked)) continue;
                    if (dy == 1 && !isPassable(grid, x, y + 2, z, blocked)) continue;
                    if (!isSupport(grid, nx, ny - 1, nz)) continue;
                    if (visited.add(packPos(nx, ny, nz))) q.add(new int[]{nx, ny, nz});
                }
            }
        }
        if (!reachedNear(visited, plan.vaultX, plan.vaultY - 1, plan.vaultZ, 2, 1)) return false;
        int keys = 0;
        for (var fp : plan.features) {
            if (fp.kind() == HeartwoodPlan.Kind.CHEST_KEY && reachedNear(visited, fp.x(), fp.y(), fp.z(), 2, 1)) keys++;
        }
        return keys == 3;
    }

    private static boolean reachedNear(Set<Long> visited, int tx, int ty, int tz, int rH, int rV) {
        for (int dx = -rH; dx <= rH; dx++)
            for (int dz = -rH; dz <= rH; dz++)
                for (int dy = -rV; dy <= rV; dy++)
                    if (visited.contains(packPos(tx + dx, ty + dy, tz + dz))) return true;
        return false;
    }

    private static Map<Long, HeartwoodPlan.Kind> indexPlan(HeartwoodPlan plan) {
        Map<Long, HeartwoodPlan.Kind> map = new HashMap<>(plan.totalEdits * 2);
        for (long key : plan.touchedChunkKeys()) {
            int cx = (int) (key >> 32), cz = (int) key;
            int x0 = cx << 4, z0 = cz << 4;
            for (long e : plan.editsInChunk(cx, cz)) {
                map.put(packPos(x0 + HeartwoodPlan.editLocalX(e), HeartwoodPlan.editY(e), z0 + HeartwoodPlan.editLocalZ(e)),
                    HeartwoodPlan.editKind(e));
            }
        }
        return map;
    }

    private static boolean isPassable(Map<Long, HeartwoodPlan.Kind> g, int x, int y, int z, Set<Long> blocked) {
        if (blocked != null && blocked.contains(packPos(x, y, z))) return false;
        var k = g.get(packPos(x, y, z));
        if (k == null) return false;
        return switch (k) {
            case AIR, BUBBLE_COLUMN, FENCE_GATE, MOSS_CARPET, COBWEB, HANGING_ROOTS, STONE_BUTTON,
                 IRON_DOOR_LOWER, IRON_DOOR_UPPER, WOOD_DOOR_LOWER, WOOD_DOOR_UPPER -> true;
            default -> false;
        };
    }

    private static boolean isSupport(Map<Long, HeartwoodPlan.Kind> g, int x, int y, int z) {
        var k = g.get(packPos(x, y, z));
        if (k == null) return false;
        return switch (k) {
            case PLANKS, STAIRS, PLINTH_STONE, SOUL_SAND, BUBBLE_COLUMN,
                 WALL_BARK, WALL_STRIPPED, WALL_MOSS, SHROOMLIGHT, FROGLIGHT -> true;
            default -> false;
        };
    }

    private static long packPos(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | ((long) (y + 1024) & 0xFFFL);
    }
    private static int unpackX(long pk) { int v = (int) (pk >>> 38); return (v & 0x2000000) != 0 ? (v | ~0x3FFFFFF) : v; }
    private static int unpackZ(long pk) { int v = (int) ((pk >>> 12) & 0x3FFFFFFL); return (v & 0x2000000) != 0 ? (v | ~0x3FFFFFF) : v; }
    private static int unpackY(long pk) { return (int) (pk & 0xFFFL) - 1024; }

    private static Map<Long, Long> applyOrder(HeartwoodPlan plan, List<Long> chunkKeys) {
        Map<Long, Long> world = new HashMap<>(plan.totalEdits * 2);
        for (long k : chunkKeys) {
            int cx = (int) (k >> 32), cz = (int) k;
            int x0 = cx << 4, z0 = cz << 4;
            for (long e : plan.editsInChunk(cx, cz)) {
                world.put(packPos(x0 + HeartwoodPlan.editLocalX(e), HeartwoodPlan.editY(e), z0 + HeartwoodPlan.editLocalZ(e)), e);
            }
        }
        return world;
    }

    private static String digest(HeartwoodPlan plan) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        List<Long> keys = new ArrayList<>(plan.touchedChunkKeys());
        Collections.sort(keys);
        for (long k : keys) {
            int cx = (int) (k >> 32), cz = (int) k;
            for (long e : plan.editsInChunk(cx, cz)) {
                for (int b = 0; b < 8; b++) md.update((byte) (e >>> (b * 8)));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }
}
