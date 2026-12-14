package forest.yggdrasil;

import java.security.MessageDigest;
import java.util.*;

/**
 * Offline verifier for HeartwoodPlan (Steps S1 & S2).
 * Tests step-by-step walkability (+/-1 Y), secret-room independence, zero dark standing spots,
 * water-lift containment, determinism, and negative-case detection across hundreds of basins.
 */
public final class HeartwoodVerify {
    public static void main(String[] args) throws Exception {
        int seedsCount = args.length > 0 ? Integer.parseInt(args[0]) : 8; // 8 seeds x 25 cells = 200 basins (or pass 48 for 1,200)
        long[] seeds = new long[seedsCount];
        long[] baseSeeds = {12345L, 42L, 9876L, 2715643205197661502L, -5956141534498808409L, 777777L, -123456789L, 31415926535L};
        for (int i = 0; i < seedsCount; i++) {
            seeds[i] = i < baseSeeds.length ? baseSeeds[i] : Noise.mix(0x9E3779B97F4A7C15L * (i + 1));
        }

        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);

        int totalBasins = 0, withLookout = 0, withoutLookout = 0;
        int walkPass = 0, walkFail = 0;
        int darkTotal = 0, waterLeaks = 0, keyCountFails = 0;
        List<Long> planMs = new ArrayList<>();
        List<Integer> editCounts = new ArrayList<>();
        int[] lookoutHeights = {100, 102, 104, 106, 108};

        for (int si = 0; si < seeds.length; si++) {
            long seed = seeds[si];
            BasinLayout.useBiomes(seed, (x, z) -> 0);
            for (int gx = -2; gx <= 2; gx++) {
                for (int gz = -2; gz <= 2; gz++) {
                    BasinLayout layout = Basin.cell(seed, gx, gz).layout(seed);
                    TreeShape tree = layout.tree();
                    // Alternate ~34% with lookout (covering heights 100..108) and ~66% without lookout
                    HeartwoodPlan.Lookout lookout = null;
                    if (Math.floorMod(totalBasins, 3) == 0) {
                        int hOff = lookoutHeights[withLookout % lookoutHeights.length];
                        double ang = layout.treeAngle + 1.1;
                        int lx = (int) Math.round(layout.treeX + 26 * Math.cos(ang));
                        int lz = (int) Math.round(layout.treeZ + 26 * Math.sin(ang));
                        int ex = (int) Math.round(layout.treeX + 58 * Math.cos(ang + 1.5));
                        int ez = (int) Math.round(layout.treeZ + 58 * Math.sin(ang + 1.5));
                        lookout = new HeartwoodPlan.Lookout(lx, tree.baseY + hOff, lz, ex, ez);
                        withLookout++;
                    } else {
                        withoutLookout++;
                    }

                    long t0 = System.nanoTime();
                    HeartwoodPlan plan = new HeartwoodPlan(layout, tree, lookout);
                    long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
                    planMs.add(elapsedMs);
                    editCounts.add(plan.totalEdits);
                    totalBasins++;

                    darkTotal += plan.darkStandingPositions;
                    int leaks = countWaterLeaks(plan);
                    waterLeaks += leaks;

                    long keyChests = plan.features.stream().filter(f -> f.kind() == HeartwoodPlan.Kind.CHEST_KEY).count();
                    if (keyChests != 3) keyCountFails++;

                    String err = verifyWalkability(plan, null);
                    if (err == null) {
                        walkPass++;
                    } else {
                        walkFail++;
                        if (walkFail <= 10) {
                            System.err.printf(Locale.ROOT, "WALK_FAIL seed=%d cell=(%d,%d) lookout=%s: %s%n",
                                seed, gx, gz, lookout != null, err);
                        }
                    }

                    // Determinism check on first 5 basins
                    if (totalBasins <= 5) {
                        HeartwoodPlan repeat = new HeartwoodPlan(layout, tree, lookout);
                        if (!digest(plan).equals(digest(repeat))) {
                            throw new AssertionError("Determinism mismatch on seed=" + seed + " cell=(" + gx + "," + gz + ")");
                        }
                    }

                    // Negative test (Section 8 #10) on first basin: block Vault entrance -> verifier MUST fail
                    if (totalBasins == 1) {
                        Set<Long> blocked = new HashSet<>();
                        for (int dx = -2; dx <= 2; dx++) {
                            for (int dz = -2; dz <= 2; dz++) {
                                for (int dy = -1; dy <= 2; dy++) {
                                    blocked.add(packPos(plan.vaultX + dx, plan.vaultY + dy, plan.vaultZ + dz));
                                }
                            }
                        }
                        String negErr = verifyWalkability(plan, blocked);
                        if (negErr == null) {
                            throw new AssertionError("Negative test FAILED: blocking vault was not detected!");
                        }
                    }
                }
            }
        }

        Collections.sort(planMs);
        long p50 = planMs.get(planMs.size() / 2);
        long p95 = planMs.get((int) Math.floor(planMs.size() * 0.95));
        long maxMs = planMs.get(planMs.size() - 1);
        double avgEdits = editCounts.stream().mapToInt(Integer::intValue).average().orElse(0);

        System.out.printf(Locale.ROOT,
            "HEARTWOOD_VERIFY basins=%d (lookout=%d no_lookout=%d) walk_ok=%d walk_fail=%d dark_spots=%d water_leaks=%d key_fails=%d avg_edits=%.0f plan_ms(p50=%d p95=%d max=%d)%n",
            totalBasins, withLookout, withoutLookout, walkPass, walkFail, darkTotal, waterLeaks, keyCountFails, avgEdits, p50, p95, maxMs);

        if (walkFail > 0 || darkTotal > 0 || waterLeaks > 0 || keyCountFails > 0) {
            System.exit(1);
        }
    }

    private static long packPos(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | ((long) (y + 1024) & 0xFFFL);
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

    private static boolean isPassable(Map<Long, HeartwoodPlan.Kind> grid, int x, int y, int z, Set<Long> blocked) {
        if (blocked != null && blocked.contains(packPos(x, y, z))) return false;
        HeartwoodPlan.Kind k = grid.get(packPos(x, y, z));
        if (k == null) return false;
        return switch (k) {
            case AIR, BUBBLE_COLUMN, FENCE_GATE, MOSS_CARPET, COBWEB, HANGING_ROOTS, STONE_BUTTON, WOOD_BUTTON, BANNER,
                 IRON_DOOR_LOWER, IRON_DOOR_UPPER, WOOD_DOOR_LOWER, WOOD_DOOR_UPPER -> true;
            default -> false;
        };
    }

    private static boolean isSupport(Map<Long, HeartwoodPlan.Kind> grid, int x, int y, int z) {
        HeartwoodPlan.Kind k = grid.get(packPos(x, y, z));
        if (k == null) return false;
        return switch (k) {
            case PLANKS, STAIRS, PLINTH_STONE, SOUL_SAND, BUBBLE_COLUMN, GUIDE_LIGHT,
                 WALL_BARK, WALL_STRIPPED, WALL_MOSS, SHROOMLIGHT, FROGLIGHT -> true;
            default -> false;
        };
    }

    private static String verifyWalkability(HeartwoodPlan plan, Set<Long> blocked) {
        Map<Long, HeartwoodPlan.Kind> grid = indexPlan(plan);
        Set<Long> visited = new HashSet<>(16384);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        int[] start = {plan.startX, plan.startY, plan.startZ};
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int sx = start[0] + dx, sy = start[1], sz = start[2] + dz;
                if (isPassable(grid, sx, sy, sz, blocked) && isPassable(grid, sx, sy + 1, sz, blocked)) {
                    long pk = packPos(sx, sy, sz);
                    if (visited.add(pk)) q.add(new int[]{sx, sy, sz});
                }
            }
        }
        int[] dx4 = {1, -1, 0, 0};
        int[] dz4 = {0, 0, 1, -1};
        while (!q.isEmpty()) {
            int[] cur = q.poll();
            int x = cur[0], y = cur[1], z = cur[2];
            HeartwoodPlan.Kind here = grid.get(packPos(x, y, z));
            if (here == HeartwoodPlan.Kind.BUBBLE_COLUMN) {
                int ny = y + 1;
                if (isPassable(grid, x, ny, z, blocked) && visited.add(packPos(x, ny, z))) {
                    q.add(new int[]{x, ny, z});
                }
            }
            for (int d = 0; d < 4; d++) {
                int nx = x + dx4[d], nz = z + dz4[d];
                for (int dy : new int[]{0, 1, -1}) {
                    int ny = y + dy;
                    if (!isPassable(grid, nx, ny, nz, blocked) || !isPassable(grid, nx, ny + 1, nz, blocked)) continue;
                    if (dy == 1 && !isPassable(grid, x, y + 2, z, blocked)) continue;
                    if (!isSupport(grid, nx, ny - 1, nz)) continue;
                    if (visited.add(packPos(nx, ny, nz))) {
                        q.add(new int[]{nx, ny, nz});
                    }
                }
            }
        }

        // Check Vault reachable (standing within 2 blocks horizontally of vault)
        if (!reachedNear(visited, plan.vaultX, plan.vaultY - 1, plan.vaultZ, 2, 1)) {
            int minY = Integer.MAX_VALUE;
            for (long pk : visited) {
                int y = (int) (pk & 0xFFFL) - 1024;
                if (y < minY) minY = y;
            }
            return "Vault unreachable at (" + plan.vaultX + "," + plan.vaultY + "," + plan.vaultZ + ") visited=" + visited.size()
                + " minY=" + minY + " baseY=" + plan.baseY + " (stopped at offset " + (minY - plan.baseY) + ")";
        }
        // Check all 3 Key Chests reachable without breaking MANGROVE_ROOTS
        int keysReached = 0;
        for (HeartwoodPlan.FeaturePoint fp : plan.features) {
            if (fp.kind() == HeartwoodPlan.Kind.CHEST_KEY) {
                if (reachedNear(visited, fp.x(), fp.y(), fp.z(), 2, 1)) keysReached++;
            }
        }
        if (keysReached != 3) {
            return "Only " + keysReached + "/3 key chests reachable without secret rooms";
        }
        return null;
    }

    private static boolean reachedNear(Set<Long> visited, int tx, int ty, int tz, int rH, int rV) {
        for (int dx = -rH; dx <= rH; dx++) {
            for (int dz = -rH; dz <= rH; dz++) {
                for (int dy = -rV; dy <= rV; dy++) {
                    if (visited.contains(packPos(tx + dx, ty + dy, tz + dz))) return true;
                }
            }
        }
        return false;
    }

    private static int countWaterLeaks(HeartwoodPlan plan) {
        int leaks = 0;
        int[] dx4 = {1, -1, 0, 0};
        int[] dz4 = {0, 0, 1, -1};
        for (long key : plan.touchedChunkKeys()) {
            int cx = (int) (key >> 32), cz = (int) key;
            long[] edits = plan.editsInChunk(cx, cz);
            for (long e : edits) {
                if (HeartwoodPlan.editKind(e) != HeartwoodPlan.Kind.BUBBLE_COLUMN) continue;
                int x = (cx << 4) + HeartwoodPlan.editLocalX(e);
                int z = (cz << 4) + HeartwoodPlan.editLocalZ(e);
                int y = HeartwoodPlan.editY(e);
                for (int d = 0; d < 4; d++) {
                    HeartwoodPlan.Kind nb = plan.blockAt(x + dx4[d], y, z + dz4[d]);
                    if (nb == HeartwoodPlan.Kind.AIR) leaks++;
                }
            }
        }
        return leaks;
    }

    private static String digest(HeartwoodPlan plan) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        List<Long> keys = new ArrayList<>(plan.touchedChunkKeys());
        Collections.sort(keys);
        for (long k : keys) {
            int cx = (int) (k >> 32), cz = (int) k;
            long[] edits = plan.editsInChunk(cx, cz);
            for (long e : edits) {
                for (int b = 0; b < 8; b++) md.update((byte) (e >>> (b * 8)));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }
}
