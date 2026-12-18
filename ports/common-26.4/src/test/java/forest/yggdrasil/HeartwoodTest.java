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
                assertRootDoor(plan, true);
                assertTrue(verifyWalkable(plan, null), "Lookout +" + hOff + " must reach Vault + 3 key chests");
            }

            // Mode 2: Without Lookout (core lift + 1x2 hidden bark sticky piston door with hidden outside wood button)
            HeartwoodPlan noLookout = new HeartwoodPlan(layout, tree, null);
            assertEquals(0, noLookout.darkStandingPositions);
            assertEquals(0, countWaterLeaks(noLookout));
            assertRootDoor(noLookout, false);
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

    @Test
    void waterLiftStopsFlushAtTopFloorWithOpenExit() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(12345L, (x, z) -> 0);
        try {
            BasinLayout layout = Basin.cell(12345L, 0, 0).layout(12345L);
            HeartwoodPlan plan = new HeartwoodPlan(layout, layout.tree(), null);
            assertEquals(2, plan.soulSandPositions.size(), "Expected both Root Lift and Core Lift");

            for (int[] ss : plan.soulSandPositions) {
                int lx = ss[0], botY = ss[1], lz = ss[2];
                assertEquals(HeartwoodPlan.Kind.SOUL_SAND, plan.blockAt(lx, botY, lz));
                int topWaterY = botY;
                while (plan.blockAt(lx, topWaterY + 1, lz) == HeartwoodPlan.Kind.BUBBLE_COLUMN) {
                    topWaterY++;
                }
                assertTrue(topWaterY > botY + 10, "Lift column must span multiple floors");
                // Water must stop flush at topY: topWaterY+1 and topWaterY+2 must be AIR
                assertEquals(HeartwoodPlan.Kind.AIR, plan.blockAt(lx, topWaterY + 1, lz), "Air above lift top");
                assertEquals(HeartwoodPlan.Kind.AIR, plan.blockAt(lx, topWaterY + 2, lz), "Headroom above lift top");
                // No fence gate blocking the top exit at topWaterY+1
                for (int d = 0; d < 4; d++) {
                    HeartwoodPlan.Kind side = plan.blockAt(lx + HeartwoodPlan.DX[d], topWaterY + 1, lz + HeartwoodPlan.DZ[d]);
                    assertNotEquals(HeartwoodPlan.Kind.FENCE_GATE, side, "Top lift exit must not be blocked by fence gate");
                }
                // At least one open AIR exit side at topWaterY+1 with solid PLANKS floor at topWaterY
                boolean hasOpenExit = false;
                for (int d = 0; d < 4; d++) {
                    int ex = lx + HeartwoodPlan.DX[d], ez = lz + HeartwoodPlan.DZ[d];
                    if (plan.blockAt(ex, topWaterY, ez) == HeartwoodPlan.Kind.PLANKS
                        && plan.blockAt(ex, topWaterY + 1, ez) == HeartwoodPlan.Kind.AIR) {
                        hasOpenExit = true;
                    }
                }
                assertTrue(hasOpenExit, "Water lift top must open flush onto PLANKS floor");
            }
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
        }
    }

    @Test
    void noFloatingLightsOrMossOutsideTrunk() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(12345L, (x, z) -> 0);
        try {
            BasinLayout layout = Basin.cell(12345L, 0, 0).layout(12345L);
            TreeShape tree = layout.tree();
            double ang = layout.treeAngle + 1.1;
            HeartwoodPlan.Lookout lo = new HeartwoodPlan.Lookout(
                (int) Math.round(layout.treeX + 26 * Math.cos(ang)), tree.baseY + 104,
                (int) Math.round(layout.treeZ + 26 * Math.sin(ang)),
                (int) Math.round(layout.treeX + 58 * Math.cos(ang + 1.5)),
                (int) Math.round(layout.treeZ + 58 * Math.sin(ang + 1.5)));
            HeartwoodPlan plan = new HeartwoodPlan(layout, tree, lo);

            List<TreeShape.Limb> woodLimbs = new ArrayList<>();
            for (var limb : tree.limbs) {
                if (limb.part() == TreeShape.Part.TRUNK || limb.part() == TreeShape.Part.ROOT || limb.part() == TreeShape.Part.GATE) {
                    woodLimbs.add(limb);
                }
            }
            for (long key : plan.touchedChunkKeys()) {
                int cx = (int) (key >> 32), cz = (int) key;
                int x0 = cx << 4, z0 = cz << 4;
                for (long e : plan.editsInChunk(cx, cz)) {
                    HeartwoodPlan.Kind k = HeartwoodPlan.editKind(e);
                    if (k != HeartwoodPlan.Kind.SHROOMLIGHT && k != HeartwoodPlan.Kind.FROGLIGHT && k != HeartwoodPlan.Kind.WALL_MOSS && k != HeartwoodPlan.Kind.GUIDE_LIGHT) continue;
                    int x = x0 + HeartwoodPlan.editLocalX(e), y = HeartwoodPlan.editY(e), z = z0 + HeartwoodPlan.editLocalZ(e);
                    boolean insideWood = false;
                    for (var limb : woodLimbs) {
                        if (limb.contains(x, y, z)) { insideWood = true; break; }
                    }
                    assertTrue(insideWood, "Floating " + k + " outside trunk wood at (" + x + "," + y + "," + z + ")");
                }
            }
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
        }
    }

    @Test
    void spiralStairsHaveNoUpwardCornerBump() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(12345L, (x, z) -> 0);
        try {
            BasinLayout layout = Basin.cell(12345L, 0, 0).layout(12345L);
            HeartwoodPlan plan = new HeartwoodPlan(layout, layout.tree(), null);
            Map<Long, HeartwoodPlan.Kind> grid = indexPlan(plan);
            int stairsChecked = 0;
            for (long key : plan.touchedChunkKeys()) {
                int cx = (int) (key >> 32), cz = (int) key;
                int x0 = cx << 4, z0 = cz << 4;
                for (long e : plan.editsInChunk(cx, cz)) {
                    if (HeartwoodPlan.editKind(e) != HeartwoodPlan.Kind.STAIRS) continue;
                    int x = x0 + HeartwoodPlan.editLocalX(e), y = HeartwoodPlan.editY(e), z = z0 + HeartwoodPlan.editLocalZ(e);
                    int ascent = HeartwoodPlan.editMeta(e) & 3;
                    int descent = (ascent + 2) & 3;
                    // On the descending side of a stair at y, the next block at the SAME y must NEVER be a full PLANKS block
                    // (a smooth corner landing must sit at y-1, never bumping upward at y!)
                    HeartwoodPlan.Kind frontSameY = grid.get(packPos(x + HeartwoodPlan.DX[descent], y, z + HeartwoodPlan.DZ[descent]));
                    assertNotEquals(HeartwoodPlan.Kind.PLANKS, frontSameY,
                        "Stair at (" + x + "," + y + "," + z + ") bumps into full PLANKS at same Y on descending side");
                    stairsChecked++;
                }
            }
            assertTrue(stairsChecked >= 100, "Expected >= 100 spiral stairs checked, got " + stairsChecked);
        } finally {
            Heartwood.clearCache();
            BasinLayout.clearWorldContext();
        }
    }

    /** Every tree (with or without Canopy Walk) must have a 100% FLUSH 1x2 Bark Jeb Door (6 extended sticky pistons + 6 heads + ABBA + waxed copper bulb). */
    private static void assertRootDoor(HeartwoodPlan plan, boolean hasLookout) {
        int ux = HeartwoodPlan.DX[plan.rootDoorOutDir], uz = HeartwoodPlan.DZ[plan.rootDoorOutDir];
        int sideX = -uz, sideZ = ux;
        int rx = plan.rootDoorX, ry = plan.rootDoorY - 1, rz = plan.rootDoorZ; // ry = baseY

        // 1) Outer face at dr=0, w=0, h=1..2 is 100% FLUSH WALL_BARK (pre-closed, zero recess!)
        assertEquals(HeartwoodPlan.Kind.WALL_BARK, plan.blockAt(rx, ry + 1, rz), "Flush bottom bark door block");
        assertEquals(HeartwoodPlan.Kind.WALL_BARK, plan.blockAt(rx, ry + 2, rz), "Flush top bark door block");
        // Zero exterior planks, banners, or shroomlights outside dr=0!
        for (int dr = 1; dr <= 3; dr++) {
            for (int w = -2; w <= 2; w++) {
                for (int h = 0; h <= 3; h++) {
                    var ext = plan.blockAt(rx + ux * dr + sideX * w, ry + h, rz + uz * dr + sideZ * w);
                    assertNotEquals(HeartwoodPlan.Kind.PLANKS, ext, "No exterior planks outside flush door");
                    assertNotEquals(HeartwoodPlan.Kind.SHROOMLIGHT, ext, "No exterior shroomlights outside flush door");
                    assertNotEquals(HeartwoodPlan.Kind.BANNER, ext, "No exterior banners outside flush door");
                }
            }
        }

        // 1b) Outer bark face at dr=0 must seal the descending wire pocket (-1, -3..-5) when outside button exists
        if (!hasLookout) {
            for (int[] wh : new int[][]{{-2, 2}, {-3, 1}, {-3, 2}, {-4, 0}, {-4, 1}, {-5, -1}, {-5, 0}}) {
                assertEquals(HeartwoodPlan.Kind.WALL_BARK,
                    plan.blockAt(rx + sideX * wh[0], ry + wh[1], rz + sideZ * wh[0]),
                    "Outer bark seal missing at dr=0 w=" + wh[0] + " h=" + wh[1]);
            }
        }
        // 1c) R2 guard: inside tunnel floor (dr=-10..-4, w=-1..+1, h=0) must be 100% solid PLANKS, and side walls (w=±2, h=1..2) must never expose redstone or AIR!
        for (int dr = -10; dr <= -4; dr++) {
            for (int w = -1; w <= 1; w++) {
                assertEquals(HeartwoodPlan.Kind.PLANKS,
                    plan.blockAt(rx + ux * dr + sideX * w, ry, rz + uz * dr + sideZ * w),
                    "Tunnel floor hole/exposed wire at dr=" + dr + " w=" + w);
            }
            for (int w : new int[]{-2, 2}) {
                for (int h : new int[]{1, 2}) {
                    var wk = plan.blockAt(rx + ux * dr + sideX * w, ry + h, rz + uz * dr + sideZ * w);
                    assertNotEquals(HeartwoodPlan.Kind.AIR, wk, "Tunnel wall hole at dr=" + dr + " w=" + w + " h=" + h);
                    assertNotEquals(HeartwoodPlan.Kind.REDSTONE_WIRE, wk, "Exposed redstone in tunnel wall at dr=" + dr + " w=" + w + " h=" + h);
                }
            }
        }

        // 2) Verify exact 6 extended sticky pistons, 6 piston heads, 1 powered comparator, 1 lit waxed copper bulb, repeaters & buttons
        int pistons = 0, heads = 0, bulbs = 0, comparators = 0, repeaters = 0, stoneButtons = 0, woodButtons = 0, mossClues = 0;
        for (int dr = -10; dr <= 2; dr++) {
            for (int w = -6; w <= 7; w++) {
                for (int h = -2; h <= 6; h++) {
                    int x = rx + ux * dr + sideX * w, y = ry + h, z = rz + uz * dr + sideZ * w;
                    long e = plan.editAt(x, y, z);
                    if (e < 0) continue;
                    var k = HeartwoodPlan.editKind(e);
                    int m = HeartwoodPlan.editMeta(e);
                    if (k == HeartwoodPlan.Kind.STICKY_PISTON) {
                        assertTrue((m & 4) != 0, "All 6 sticky pistons must start EXTENDED=true");
                        pistons++;
                    } else if (k == HeartwoodPlan.Kind.PISTON_HEAD) {
                        heads++;
                    } else if (k == HeartwoodPlan.Kind.COPPER_BULB_LIT) {
                        bulbs++;
                    } else if (k == HeartwoodPlan.Kind.COMPARATOR) {
                        assertTrue((m & 4) != 0, "Comparator must start POWERED=true");
                        comparators++;
                    } else if (k == HeartwoodPlan.Kind.REPEATER) {
                        repeaters++;
                    } else if (k == HeartwoodPlan.Kind.STONE_BUTTON) {
                        stoneButtons++;
                    } else if (k == HeartwoodPlan.Kind.WOOD_BUTTON) {
                        woodButtons++;
                    } else if (k == HeartwoodPlan.Kind.MOSS_CARPET && dr >= 1) {
                        mossClues++;
                    }
                }
            }
        }
        assertEquals(6, pistons, "Expected 6 extended sticky pistons (2 front + 4 side)");
        assertEquals(6, heads, "Expected 6 sticky piston heads matching extended pistons");
        assertEquals(1, bulbs, "Expected 1 waxed copper bulb T-flip-flop");
        assertEquals(1, comparators, "Expected 1 powered comparator");
        assertEquals(hasLookout ? 10 : 11, repeaters, "Expected exact ABBA + SP + FP (+ outside refresh) repeaters");
        assertEquals(1, stoneButtons, "Expected 1 inside stone button on every tree");
        assertEquals(hasLookout ? 0 : 1, woodButtons, "Expected hidden outside dark-oak button ONLY when no Canopy Walk");
        if (hasLookout) {
            assertEquals(0, mossClues, "Canopy Walk trees must have zero exterior moss clues");
        } else {
            assertTrue(mossClues >= 1 && mossClues <= 2, "Non-lookout trees should have 1-2 subtle moss carpet clues, got " + mossClues);
        }
        simulateFlushDoorRedstone(plan, hasLookout);
    }

    /**
     * Exact Mojang-rules Minecraft redstone support + tick-by-tick physics simulator for the 6-piston 1x2 Flush Bark Jeb Door.
     * Models:
     * - Zero floating wires, repeaters, or comparators (every redstone element sits on an opaque solid block)
     * - Exact button hold durations: STONE_BUTTON = 10 redstone ticks, WOOD_BUTTON = 15 redstone ticks
     * - Exact RedStoneWireBlock.getDirectSignal() -> weak/soft power on opaque conductors (powers pistons/diodes/bulbs, NOT wire)
     * - Exact PistonBaseBlock.getNeighborSignal() including Quasi-Connectivity on pos.above() (all 5 non-DOWN dirs including facing!)
     * - Steady state, inside button OPEN & CLOSE, and (when !hasLookout) outside dark-oak button OPEN & CLOSE with 0 jams
     */
    private static void simulateFlushDoorRedstone(HeartwoodPlan plan, boolean hasLookout) {
        int ux = HeartwoodPlan.DX[plan.rootDoorOutDir], uz = HeartwoodPlan.DZ[plan.rootDoorOutDir];
        int sideX = -uz, sideZ = ux;
        int rx = plan.rootDoorX, ry = plan.rootDoorY - 1, rz = plan.rootDoorZ;

        // Build mutable local block grid (world coords -> kind, meta)
        Map<Long, HeartwoodPlan.Kind> kinds = new HashMap<>();
        Map<Long, Integer> metas = new HashMap<>();
        long bulbPos = 0L, insideBtnPos = 0L, outsideBtnPos = 0L;
        int insideBtnDir = 0, outsideBtnDir = 0;

        for (int dr = -12; dr <= 3; dr++) {
            for (int w = -7; w <= 8; w++) {
                for (int h = -3; h <= 7; h++) {
                    int x = rx + ux * dr + sideX * w, y = ry + h, z = rz + uz * dr + sideZ * w;
                    long e = plan.editAt(x, y, z);
                    if (e < 0) continue;
                    long pk = packPos(x, y, z);
                    var k = HeartwoodPlan.editKind(e);
                    int m = HeartwoodPlan.editMeta(e);
                    kinds.put(pk, k);
                    metas.put(pk, m);
                    if (k == HeartwoodPlan.Kind.COPPER_BULB_LIT) bulbPos = pk;
                    if (k == HeartwoodPlan.Kind.STONE_BUTTON) { insideBtnPos = pk; insideBtnDir = m & 3; }
                    if (k == HeartwoodPlan.Kind.WOOD_BUTTON) { outsideBtnPos = pk; outsideBtnDir = m & 3; }
                }
            }
        }
        assertTrue(bulbPos != 0L && insideBtnPos != 0L, "Missing bulb or inside button");
        if (!hasLookout) assertTrue(outsideBtnPos != 0L, "Missing outside dark-oak button");

        // 1) STRICT SUPPORT CHECK: every wire/repeater/comparator must sit on an opaque solid block!
        for (var entry : kinds.entrySet()) {
            var k = entry.getValue();
            if (k == HeartwoodPlan.Kind.REDSTONE_WIRE || k == HeartwoodPlan.Kind.REPEATER || k == HeartwoodPlan.Kind.COMPARATOR) {
                long pk = entry.getKey();
                int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                var below = kinds.get(packPos(x, y - 1, z));
                assertTrue(isOpaqueConductor(below),
                    "FLOATING " + k + " at (" + x + "," + y + "," + z + ") sitting on " + below);
            }
        }

        // Simulation state
        boolean[] bulbLit = { true };
        boolean[] bulbPowered = { false };
        Map<Long, Boolean> diodeOn = new HashMap<>();
        Map<Long, Integer> diodeCountdown = new HashMap<>();
        Map<Long, Boolean> diodePending = new HashMap<>();
        for (var entry : kinds.entrySet()) {
            var k = entry.getValue();
            long pk = entry.getKey();
            int m = metas.get(pk);
            if (k == HeartwoodPlan.Kind.COMPARATOR) diodeOn.put(pk, (m & 4) != 0);
            else if (k == HeartwoodPlan.Kind.REPEATER) diodeOn.put(pk, (m & 16) != 0);
        }

        final long fBulb = bulbPos;
        Runnable assertClosed = () -> {
            assertTrue(bulbLit[0], "Bulb should be LIT when closed");
            for (int h : new int[]{1, 2}) {
                assertEquals(HeartwoodPlan.Kind.WALL_BARK, kinds.get(packPos(rx, ry + h, rz)), "Flush outer bark at h=" + h);
                assertEquals(HeartwoodPlan.Kind.PISTON_HEAD, kinds.get(packPos(rx - ux, ry + h, rz - uz)), "Front piston head at h=" + h);
                long fp = packPos(rx - ux * 2, ry + h, rz - uz * 2);
                assertEquals(HeartwoodPlan.Kind.STICKY_PISTON, kinds.get(fp), "Front piston at h=" + h);
                assertTrue((metas.get(fp) & 4) != 0, "Front piston must be EXTENDED when closed at h=" + h);
                for (int dr : new int[]{-2, -1}) {
                    long sp = packPos(rx + ux * dr + sideX * 2, ry + h, rz + uz * dr + sideZ * 2);
                    assertEquals(HeartwoodPlan.Kind.STICKY_PISTON, kinds.get(sp), "Side piston at dr=" + dr + " h=" + h);
                    assertTrue((metas.get(sp) & 4) != 0, "Side piston must be EXTENDED when closed");
                }
            }
        };
        Runnable assertOpen = () -> {
            assertFalse(bulbLit[0], "Bulb should be OFF when open");
            for (int dr = 0; dr >= -2; dr--) {
                for (int h : new int[]{1, 2}) {
                    assertEquals(HeartwoodPlan.Kind.AIR, kinds.get(packPos(rx + ux * dr, ry + h, rz + uz * dr)),
                        "Opened 1x2 flush passage must be AIR at dr=" + dr + " h=" + h);
                }
            }
        };

        // Tick runner with exact Mojang button hold times (STONE=10 redstone ticks, WOOD=15 redstone ticks) and full QC!
        java.util.function.BiConsumer<Long, Integer> pressAndSimulate = (btnPos, btnDir) -> {
            int holdTicks = (btnPos == 0L) ? 0 : (kinds.get(btnPos) == HeartwoodPlan.Kind.WOOD_BUTTON ? 15 : 10);
            for (int tick = 0; tick < 35; tick++) {
                boolean pressed = (btnPos != 0L && tick < holdTicks);
                long activeBtn = pressed ? btnPos : 0L;
                long btnAttached = 0L;
                if (pressed) {
                    int bx = unpackX(btnPos), by = unpackY(btnPos), bz = unpackZ(btnPos);
                    int opp = (btnDir + 2) & 3;
                    btnAttached = packPos(bx + HeartwoodPlan.DX[opp], by, bz + HeartwoodPlan.DZ[opp]);
                }

                // 1) Advance pending diode schedules
                for (long pk : new ArrayList<>(diodeCountdown.keySet())) {
                    int rem = diodeCountdown.get(pk) - 1;
                    if (rem <= 0) {
                        diodeCountdown.remove(pk);
                        diodeOn.put(pk, diodePending.remove(pk));
                    } else {
                        diodeCountdown.put(pk, rem);
                    }
                }

                // 2) Compute strong power on opaque conductors
                Map<Long, Integer> strong = new HashMap<>();
                if (btnAttached != 0L && isOpaqueConductor(kinds.get(btnAttached))) strong.put(btnAttached, 15);
                for (var de : diodeOn.entrySet()) {
                    if (!de.getValue()) continue;
                    long pk = de.getKey();
                    int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                    int outD = ((metas.get(pk) & 3) + 2) & 3;
                    long front = packPos(x + HeartwoodPlan.DX[outD], y, z + HeartwoodPlan.DZ[outD]);
                    if (isOpaqueConductor(kinds.get(front))) strong.put(front, 15);
                }

                // 3) Compute redstone wire power via BFS (RedStoneWireBlock sets shouldSignal=false, so weak opaque blocks do NOT power wire!)
                Map<Long, Integer> wirePow = new HashMap<>();
                ArrayDeque<Long> wq = new ArrayDeque<>();
                for (var entry : kinds.entrySet()) {
                    if (entry.getValue() != HeartwoodPlan.Kind.REDSTONE_WIRE) continue;
                    long pk = entry.getKey();
                    int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                    int p = 0;
                    for (int[] off : new int[][]{{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}}) {
                        long nb = packPos(x + off[0], y + off[1], z + off[2]);
                        p = Math.max(p, strong.getOrDefault(nb, 0));
                        if (nb == activeBtn) p = 15;
                    }
                    for (int d = 0; d < 4; d++) {
                        long nb = packPos(x + HeartwoodPlan.DX[d], y, z + HeartwoodPlan.DZ[d]);
                        var nk = kinds.get(nb);
                        if ((nk == HeartwoodPlan.Kind.REPEATER || nk == HeartwoodPlan.Kind.COMPARATOR)
                                && Boolean.TRUE.equals(diodeOn.get(nb))) {
                            // Diode at nb outputs toward (nb - FACING): matches pk if nb.facing == d!
                            if ((metas.get(nb) & 3) == d) p = 15;
                        }
                    }
                    if (p > 0) { wirePow.put(pk, p); wq.add(pk); }
                }
                while (!wq.isEmpty()) {
                    long pk = wq.poll();
                    int p = wirePow.get(pk);
                    if (p <= 1) continue;
                    int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                    boolean upClear = !isOpaqueConductor(kinds.get(packPos(x, y + 1, z)));
                    for (int d = 0; d < 4; d++) {
                        int nx = x + HeartwoodPlan.DX[d], nz = z + HeartwoodPlan.DZ[d];
                        long same = packPos(nx, y, nz);
                        if (kinds.get(same) == HeartwoodPlan.Kind.REDSTONE_WIRE && wirePow.getOrDefault(same, 0) < p - 1) {
                            wirePow.put(same, p - 1); wq.add(same);
                        }
                        if (upClear) {
                            long up = packPos(nx, y + 1, nz);
                            if (kinds.get(up) == HeartwoodPlan.Kind.REDSTONE_WIRE && wirePow.getOrDefault(up, 0) < p - 1) {
                                wirePow.put(up, p - 1); wq.add(up);
                            }
                        }
                        if (!isOpaqueConductor(kinds.get(packPos(nx, y, nz)))) {
                            long dn = packPos(nx, y - 1, nz);
                            if (kinds.get(dn) == HeartwoodPlan.Kind.REDSTONE_WIRE && wirePow.getOrDefault(dn, 0) < p - 1) {
                                wirePow.put(dn, p - 1); wq.add(dn);
                            }
                        }
                    }
                }

                // 4) Compute weak/direct signal on opaque conductors (Mojang SignalGetter.getDirectSignalTo with shouldSignal=true:
                //    strong power OR powered wire on top OR powered wire horizontally pointing into the opaque block!)
                Map<Long, Integer> weak = new HashMap<>(strong);
                for (var we : wirePow.entrySet()) {
                    int p = we.getValue();
                    if (p <= 0) continue;
                    long pk = we.getKey();
                    int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                    long below = packPos(x, y - 1, z);
                    if (isOpaqueConductor(kinds.get(below))) weak.merge(below, p, Math::max);
                    boolean[] conn = wireConnections(kinds, x, y, z);
                    for (int d = 0; d < 4; d++) {
                        if (!conn[d]) continue;
                        long nb = packPos(x + HeartwoodPlan.DX[d], y, z + HeartwoodPlan.DZ[d]);
                        if (isOpaqueConductor(kinds.get(nb))) weak.merge(nb, p, Math::max);
                    }
                }

                // 5) Toggle Waxed Copper Bulb on rising edge of hasNeighborSignal (exact CopperBulbBlock)
                int bx = unpackX(fBulb), by = unpackY(fBulb), bz = unpackZ(fBulb);
                boolean bulbSig = weak.getOrDefault(fBulb, 0) > 0
                        || hasNeighborSignalTo(kinds, metas, diodeOn, wirePow, weak, activeBtn, bx, by, bz, -1, false);
                if (bulbSig != bulbPowered[0]) {
                    if (!bulbPowered[0]) bulbLit[0] = !bulbLit[0];
                    bulbPowered[0] = bulbSig;
                }

                // 6) Schedule diode updates (comparator & repeaters)
                for (long pk : diodeOn.keySet()) {
                    var k = kinds.get(pk);
                    int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                    int f = metas.get(pk) & 3;
                    long inPos = packPos(x + HeartwoodPlan.DX[f], y, z + HeartwoodPlan.DZ[f]);
                    boolean wantOn;
                    int delay;
                    if (k == HeartwoodPlan.Kind.COMPARATOR) {
                        wantOn = (inPos == fBulb) && bulbLit[0];
                        delay = 1;
                        for (int sd : new int[]{(f + 1) & 3, (f + 3) & 3}) {
                            long sidePos = packPos(x + HeartwoodPlan.DX[sd], y, z + HeartwoodPlan.DZ[sd]);
                            assertEquals(0, wirePow.getOrDefault(sidePos, 0), "Comparator must not have side wire signal");
                        }
                    } else {
                        int inSig = Math.max(wirePow.getOrDefault(inPos, 0), weak.getOrDefault(inPos, 0));
                        var ik = kinds.get(inPos);
                        if ((ik == HeartwoodPlan.Kind.REPEATER || ik == HeartwoodPlan.Kind.COMPARATOR)
                                && Boolean.TRUE.equals(diodeOn.get(inPos)) && (metas.get(inPos) & 3) == f) {
                            inSig = 15;
                        }
                        if (inPos == activeBtn) inSig = 15;
                        wantOn = inSig > 0;
                        delay = ((metas.get(pk) >> 2) & 3) + 1;
                    }
                    boolean cur = diodeOn.get(pk);
                    if (wantOn != cur && !diodeCountdown.containsKey(pk)) {
                        diodeCountdown.put(pk, delay);
                        diodePending.put(pk, wantOn);
                    }
                }

                // 7) Evaluate ALL Sticky Pistons with EXACT Mojang PistonBaseBlock.getNeighborSignal (including Quasi-Connectivity!)
                List<Long> pistonsNow = new ArrayList<>();
                for (var entry : kinds.entrySet()) {
                    if (entry.getValue() == HeartwoodPlan.Kind.STICKY_PISTON) pistonsNow.add(entry.getKey());
                }
                for (long pk : pistonsNow) {
                    if (kinds.get(pk) != HeartwoodPlan.Kind.STICKY_PISTON) continue; // may have been moved by another piston
                    int x = unpackX(pk), y = unpackY(pk), z = unpackZ(pk);
                    int m = metas.get(pk);
                    int f = m & 3;
                    boolean ext = (m & 4) != 0;
                    // Exact PistonBaseBlock.getNeighborSignal(level, pos, facing):
                    //   a) 5 neighbors of pos excluding facing
                    //   b) Quasi-Connectivity: 5 neighbors of pos.above() excluding DOWN (INCLUDING facing!)
                    boolean pow = hasNeighborSignalTo(kinds, metas, diodeOn, wirePow, weak, activeBtn, x, y, z, f, false)
                            || hasNeighborSignalTo(kinds, metas, diodeOn, wirePow, weak, activeBtn, x, y + 1, z, -1, true);

                    long headPos = packPos(x + HeartwoodPlan.DX[f], y, z + HeartwoodPlan.DZ[f]);
                    long farPos = packPos(x + HeartwoodPlan.DX[f] * 2, y, z + HeartwoodPlan.DZ[f] * 2);
                    if (pow && !ext) {
                        var movedK = kinds.get(headPos);
                        int movedM = metas.getOrDefault(headPos, 0);
                        if (movedK != null && movedK != HeartwoodPlan.Kind.AIR) {
                            assertFalse(movedK == HeartwoodPlan.Kind.STICKY_PISTON && (movedM & 4) != 0,
                                "PISTON JAM: tried to push an extended piston at tick=" + tick);
                            assertEquals(HeartwoodPlan.Kind.AIR, kinds.get(farPos),
                                "PISTON JAM: target farPos not AIR on extend at tick=" + tick);
                            kinds.put(farPos, movedK); metas.put(farPos, movedM);
                        }
                        kinds.put(headPos, HeartwoodPlan.Kind.PISTON_HEAD); metas.put(headPos, f);
                        metas.put(pk, f | 4);
                    } else if (!pow && ext) {
                        assertEquals(HeartwoodPlan.Kind.PISTON_HEAD, kinds.get(headPos), "Missing piston head on retract");
                        var pulledK = kinds.get(farPos);
                        int pulledM = metas.getOrDefault(farPos, 0);
                        if (pulledK == HeartwoodPlan.Kind.STICKY_PISTON && (pulledM & 4) != 0) {
                            throw new AssertionError("PISTON JAM: side piston tried to pull extended front piston at tick=" + tick);
                        }
                        if (pulledK != null && pulledK != HeartwoodPlan.Kind.AIR) {
                            kinds.put(headPos, pulledK); metas.put(headPos, pulledM);
                            kinds.put(farPos, HeartwoodPlan.Kind.AIR); metas.put(farPos, 0);
                        } else {
                            kinds.put(headPos, HeartwoodPlan.Kind.AIR); metas.put(headPos, 0);
                        }
                        metas.put(pk, f);
                    }
                }
            }
        };

        // Run full verification sequence!
        pressAndSimulate.accept(0L, 0); // Steady state check (no button pressed)
        assertClosed.run();

        pressAndSimulate.accept(insideBtnPos, insideBtnDir); // Inside stone button (10t) -> OPEN
        assertOpen.run();

        pressAndSimulate.accept(insideBtnPos, insideBtnDir); // Inside stone button (10t) -> CLOSE
        assertClosed.run();

        if (!hasLookout) {
            pressAndSimulate.accept(outsideBtnPos, outsideBtnDir); // Outside dark-oak button (15t) -> OPEN
            assertOpen.run();

            pressAndSimulate.accept(outsideBtnPos, outsideBtnDir); // Outside dark-oak button (15t) -> CLOSE
            assertClosed.run();
        }
    }

    /**
     * Exact Mojang SignalGetter.hasSignal() check across neighbors of (tx, ty, tz).
     * excludeHorizDir >= 0 skips that horizontal direction (used for piston's own facing);
     * excludeDown = true skips (tx, ty-1, tz) (used for piston Quasi-Connectivity on pos.above()).
     */
    private static boolean hasNeighborSignalTo(
            Map<Long, HeartwoodPlan.Kind> kinds, Map<Long, Integer> metas,
            Map<Long, Boolean> diodeOn, Map<Long, Integer> wirePow, Map<Long, Integer> weak,
            long activeBtn, int tx, int ty, int tz, int excludeHorizDir, boolean excludeDown) {
        // Horizontal neighbors d = 0..3 (neighbor sits at (tx + DX[d], ty, tz + DZ[d]))
        for (int d = 0; d < 4; d++) {
            if (d == excludeHorizDir) continue;
            int nx = tx + HeartwoodPlan.DX[d], nz = tz + HeartwoodPlan.DZ[d];
            long nb = packPos(nx, ty, nz);
            if (nb == activeBtn) return true;
            var nk = kinds.get(nb);
            if (isOpaqueConductor(nk) && weak.getOrDefault(nb, 0) > 0) return true;
            if ((nk == HeartwoodPlan.Kind.REPEATER || nk == HeartwoodPlan.Kind.COMPARATOR)
                    && Boolean.TRUE.equals(diodeOn.get(nb)) && (metas.get(nb) & 3) == d) {
                return true;
            }
            if (nk == HeartwoodPlan.Kind.REDSTONE_WIRE && wirePow.getOrDefault(nb, 0) > 0) {
                int dirFromNbToTarget = (d + 2) & 3;
                if (wireConnections(kinds, nx, ty, nz)[dirFromNbToTarget]) return true;
            }
        }
        // Above neighbor (tx, ty + 1, tz)
        long up = packPos(tx, ty + 1, tz);
        if (up == activeBtn) return true;
        var uk = kinds.get(up);
        if (isOpaqueConductor(uk) && weak.getOrDefault(up, 0) > 0) return true;
        if (uk == HeartwoodPlan.Kind.REDSTONE_WIRE && wirePow.getOrDefault(up, 0) > 0) return true;
        // Below neighbor (tx, ty - 1, tz)
        if (!excludeDown) {
            long dn = packPos(tx, ty - 1, tz);
            if (dn == activeBtn) return true;
            var dk = kinds.get(dn);
            if (isOpaqueConductor(dk) && weak.getOrDefault(dn, 0) > 0) return true;
        }
        return false;
    }

    private static boolean isOpaqueConductor(HeartwoodPlan.Kind k) {
        return k == HeartwoodPlan.Kind.WALL_BARK || k == HeartwoodPlan.Kind.PLANKS || k == HeartwoodPlan.Kind.COPPER_BULB_LIT;
    }

    private static boolean[] wireConnections(Map<Long, HeartwoodPlan.Kind> kinds, int x, int y, int z) {
        boolean[] raw = new boolean[4];
        boolean upClear = !isOpaqueConductor(kinds.get(packPos(x, y + 1, z)));
        int count = 0;
        for (int d = 0; d < 4; d++) {
            int nx = x + HeartwoodPlan.DX[d], nz = z + HeartwoodPlan.DZ[d];
            var sk = kinds.get(packPos(nx, y, nz));
            boolean c = (sk == HeartwoodPlan.Kind.REDSTONE_WIRE || sk == HeartwoodPlan.Kind.REPEATER
                    || sk == HeartwoodPlan.Kind.COMPARATOR || sk == HeartwoodPlan.Kind.STONE_BUTTON
                    || sk == HeartwoodPlan.Kind.WOOD_BUTTON);
            if (!c && upClear && kinds.get(packPos(nx, y + 1, nz)) == HeartwoodPlan.Kind.REDSTONE_WIRE) c = true;
            if (!c && !isOpaqueConductor(sk) && kinds.get(packPos(nx, y - 1, nz)) == HeartwoodPlan.Kind.REDSTONE_WIRE) c = true;
            raw[d] = c;
            if (c) count++;
        }
        if (count == 0) return new boolean[]{true, true, true, true}; // crossState '+'
        // In Minecraft, a wire connected on only 1 axis extends to the opposite side too (straight line)!
        boolean[] out = raw.clone();
        boolean ns = raw[0] || raw[2], ew = raw[1] || raw[3];
        if (ns && !ew) { out[0] = true; out[2] = true; }
        if (ew && !ns) { out[1] = true; out[3] = true; }
        return out;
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
            case AIR, BUBBLE_COLUMN, FENCE_GATE, MOSS_CARPET, COBWEB, HANGING_ROOTS, STONE_BUTTON, WOOD_BUTTON, BANNER,
                 IRON_DOOR_LOWER, IRON_DOOR_UPPER, WOOD_DOOR_LOWER, WOOD_DOOR_UPPER -> true;
            default -> false;
        };
    }

    private static boolean isSupport(Map<Long, HeartwoodPlan.Kind> g, int x, int y, int z) {
        var k = g.get(packPos(x, y, z));
        if (k == null) return false;
        return switch (k) {
            case PLANKS, STAIRS, PLINTH_STONE, SOUL_SAND, BUBBLE_COLUMN, GUIDE_LIGHT,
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
