package forest.yggdrasil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import java.util.stream.IntStream;

/**
 * Offline check of the fallen branches, without Minecraft.
 * Shapes on synthetic ground: a player standing outside can walk in to the end of the hollow, no sand or ice is in it, the
 * wood is one piece, the reach and size stay bounded, the same inputs give the same blocks, and a keeper's room is
 * closed, furnished and lit.
 * Placement in real basins: every branch can be walked into from the basin floor, and nothing lands on water, paths, the
 * town, the landing, logs or other branches.
 * Arguments: [shapes] [basins]; exits non-zero on any failure.
 */
public final class BranchCheck {
    private static int failures;

    private static void fail(String what) {
        if (failures++ < 20) System.out.println("FAIL " + what);
    }

    public static void main(String[] args) {
        int shapes = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        int basins = args.length > 1 ? Integer.parseInt(args[1]) : 300;
        shapes(shapes);
        basins(basins);
        if (failures > 0) throw new AssertionError(failures + " branch check failure(s)");
        System.out.println("BRANCH_CHECK OK");
    }

    private static void shapes(int count) {
        var variants = BranchShape.Variant.values();
        int rejected = 0, skipped = 0, skippedGentle = 0;
        int[] sizes = new int[count];
        int reachMax = 0, built = 0;
        long start = System.nanoTime();
        for (int i = 0; i < count; i++) {
            boolean inhabited = i % 3 == 0;
            var variant = variants[i % variants.length];
            long seed = Noise.hash(9001, i, 3);
            int shift = (int) (Noise.unit(Noise.mix(seed)) * 500);
            double amplitude = Noise.unit(Noise.mix(seed ^ 5)) * 1.6;
            double yaw = Noise.unit(Noise.mix(seed ^ 7)) * Math.PI * 2;
            // Every fourth branch lies across a ledge two to four blocks high, where not every mouth can be reached.
            int ledge = i % 4 == 3 ? 2 + i / 4 % 3 : 0;
            IntBinaryOperator land = (x, z) -> ground(x, z, shift, amplitude) + (Math.floorMod(x + z + shift, 60) < 30 ? ledge : 0);
            var frame = BranchShape.frame(seed, 8, 8, yaw, inhabited);
            int[] ground = new int[BranchShape.POINTS];
            for (int k = 0; k < ground.length; k++) ground[k] = land.applyAsInt(frame.sampleX(k), frame.sampleZ(k));
            if (BranchShape.relief(ground) > BranchShape.MAX_RELIEF) {
                rejected++;
                continue;
            }
            var b = BranchShape.lay(frame, variant, ground);
            if (b == null) {
                skipped++;
                if (ledge == 0) skippedGentle++;
                continue;
            }
            built++;
            sizes[i] = b.blocks.size();
            int reach = Math.max(Math.max(b.maxX - 8, 8 - b.minX), Math.max(b.maxZ - 8, 8 - b.minZ));
            reachMax = Math.max(reachMax, reach);
            String id = "shape " + i + " " + variant + (inhabited ? " inhabited" : "");
            if (reach > BranchShape.REACH) fail(id + ": reaches " + reach);
            if (b.blocks.size() > 6500) fail(id + ": " + b.blocks.size() + " blocks");
            if (!walks(b, land)) fail(id + ": cannot be walked into from outside");
            if (!onePiece(b)) fail(id + ": wood is split");
            for (var e : b.blocks.entrySet()) {
                int x = BranchShape.keyX(e.getKey()), y = BranchShape.keyY(e.getKey()), z = BranchShape.keyZ(e.getKey());
                var kind = e.getValue().kind();
                boolean inTheWay = b.top(kind, x, y, z) == BranchShape.Dressing.SAND && open(b, x, y + 1, z);
                if (b.under(kind, x, y, z) == BranchShape.Dressing.ICICLE)
                    for (int k = 1; k <= b.hangingLength(x, y, z); k++) inTheWay |= open(b, x, y - k, z);
                if (inTheWay) {
                    fail(id + ": sand or an icicle in the passage");
                    break;
                }
            }
            var again = new BranchShape(BranchShape.frame(seed, 8, 8, yaw, inhabited), variant, ground.clone());
            if (!again.blocks.equals(b.blocks)) fail(id + ": not deterministic");
            if (inhabited) room(b, id);
        }
        int[] sorted = Arrays.stream(sizes).filter(s -> s > 0).sorted().toArray();
        System.out.printf("shapes built=%d rejected=%d skipped=%d (%d without a ledge) maxReach=%d blocks p50=%d max=%d time=%.2fms%n",
            built, rejected, skipped, skippedGentle, reachMax, sorted[sorted.length / 2], sorted[sorted.length - 1],
            (System.nanoTime() - start) / 1e6 / Math.max(1, built));
        if (skipped == 0) fail("no ledge was steep enough to try the rule that skips a spot");
        if (skippedGentle > built / 100) fail("skipped " + skippedGentle + " spots on gentle ground");
    }

    private static int ground(int x, int z, int shift, double amplitude) {
        return (int) Math.round(70 + amplitude * (2.2 * Math.sin((x + shift) * .06) + 1.6 * Math.cos((z - shift) * .075)));
    }

    private static boolean open(BranchShape b, int x, int y, int z) {
        var c = b.at(x, y, z);
        return c != null && (c.kind() == BranchShape.Kind.AIR || c.kind() == BranchShape.Kind.DOOR_LOWER
            || c.kind() == BranchShape.Kind.DOOR_UPPER);
    }

    private static boolean stands(BranchShape b, int x, int y, int z) {
        var under = b.at(x, y - 1, z);
        return open(b, x, y, z) && open(b, x, y + 1, z) && under != null && !open(b, x, y - 1, z);
    }

    /** Whether a body can be at (x,y,z): the plan decides where it has a block, the land everywhere else. */
    private static boolean free(BranchShape b, IntBinaryOperator land, int x, int y, int z) {
        return b.at(x, y, z) == null ? y > land.applyAsInt(x, z) : open(b, x, y, z);
    }

    /**
     * From the ground outside to the end of the hollow, through a keeper's doors, never more than one block up or down a
     * step, so the same way leads back out. Starts where the way in ends, which has to be well in front of the mouth.
     */
    private static boolean walks(BranchShape b, IntBinaryOperator land) {
        var f = b.frame;
        int x0 = f.wayX(BranchShape.FRONT - 1), z0 = f.wayZ(BranchShape.FRONT - 1), y0 = land.applyAsInt(x0, z0) + 1;
        if ((x0 + .5 - f.px(0)) * f.dx() + (z0 + .5 - f.pz(0)) * f.dz() > -2.5) return false;
        var queue = new ArrayDeque<Long>();
        var seen = new HashSet<Long>();
        queue.add(BranchShape.key(x0, y0, z0));
        int tx = b.blockX(b.hollow - 3, 0), tz = b.blockZ(b.hollow - 3, 0), ty = b.floorY(b.hollow - 3) + 1;
        int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            long k = queue.poll();
            if (!seen.add(k)) continue;
            int x = BranchShape.keyX(k), y = BranchShape.keyY(k), z = BranchShape.keyZ(k);
            if (Math.abs(x - tx) <= 1 && Math.abs(z - tz) <= 1 && Math.abs(y - ty) <= 1) return true;
            if (Math.hypot(x - x0, z - z0) > BranchShape.REACH) continue;
            for (int[] d : around)
                for (int dy = -1; dy <= 1; dy++) {
                    int nx = x + d[0], ny = y + dy, nz = z + d[1];
                    if (free(b, land, nx, ny, nz) && free(b, land, nx, ny + 1, nz) && !free(b, land, nx, ny - 1, nz)
                            && (dy < 1 || free(b, land, x, y + 2, z)) && (dy > -1 || free(b, land, nx, y + 1, nz)))
                        queue.add(BranchShape.key(nx, ny, nz));
                }
        }
        return false;
    }

    /** At least 98.5% of the wood touches the piece that holds the middle of the trunk (jagged splinters may not). */
    private static boolean onePiece(BranchShape b) {
        Set<Long> wood = new HashSet<>();
        for (var e : b.blocks.entrySet())
            if (e.getValue().kind() == BranchShape.Kind.BARK || e.getValue().kind() == BranchShape.Kind.STRIPPED)
                wood.add(e.getKey());
        if (wood.isEmpty()) return false;
        var queue = new ArrayDeque<Long>();
        var seen = new HashSet<Long>();
        int mid = b.blockX((int) (b.frame.length() * .7), 0), midZ = b.blockZ((int) (b.frame.length() * .7), 0);
        for (long k : wood)
            if (BranchShape.keyX(k) == mid && BranchShape.keyZ(k) == midZ) {
                queue.add(k);
                break;
            }
        while (!queue.isEmpty()) {
            long k = queue.poll();
            if (!seen.add(k)) continue;
            int x = BranchShape.keyX(k), y = BranchShape.keyY(k), z = BranchShape.keyZ(k);
            for (int i = -1; i <= 1; i++)
                for (int j = -1; j <= 1; j++)
                    for (int l = -1; l <= 1; l++) {
                        long m = BranchShape.key(x + i, y + j, z + l);
                        if (wood.contains(m) && !seen.contains(m)) queue.add(m);
                    }
        }
        return seen.size() >= wood.size() * .985;
    }

    private static void room(BranchShape b, String id) {
        List<long[]> lights = new ArrayList<>();
        int doors = 0, beds = 0, stoves = 0, barrels = 0, chests = 0;
        for (var e : b.blocks.entrySet()) {
            int x = BranchShape.keyX(e.getKey()), y = BranchShape.keyY(e.getKey()), z = BranchShape.keyZ(e.getKey());
            var kind = e.getValue().kind();
            switch (kind) {
                case LIGHT -> lights.add(new long[] {x, y, z});
                case DOOR_LOWER -> doors++;
                case BED_FOOT, BED_HEAD -> beds++;
                case STOVE -> stoves++;
                case BARREL -> barrels++;
                case CHEST -> chests++;
                default -> {}
            }
            boolean furniture = kind == BranchShape.Kind.BED_FOOT || kind == BranchShape.Kind.BED_HEAD
                || kind == BranchShape.Kind.STOVE || kind == BranchShape.Kind.BARREL || kind == BranchShape.Kind.TABLE
                || kind == BranchShape.Kind.CHEST || kind == BranchShape.Kind.DOOR_LOWER;
            if (furniture && (b.at(x, y - 1, z) == null || open(b, x, y - 1, z))) fail(id + ": " + kind + " floats");
        }
        if (doors != 2 || beds != 2 || stoves != 1 || barrels != 1 || chests != 1)
            fail(id + ": doors=" + doors + " beds=" + beds + " stoves=" + stoves + " barrels=" + barrels + " chests=" + chests);
        if (!stands(b, b.keeperX, b.keeperY, b.keeperZ)) fail(id + ": the keeper has no room to stand");
        // Every open floor cell of the room gets block light (a light level falls by one per block).
        for (int i = b.wallA + 1; i < b.wallB; i++)
            for (int s = -5; s <= 5; s++) {
                int x = b.blockX(i, s), z = b.blockZ(i, s), y = b.floorY(i) + 1;
                if (!stands(b, x, y, z)) continue;
                boolean lit = false;
                for (long[] l : lights) lit |= Math.abs(l[0] - x) + Math.abs(l[1] - y) + Math.abs(l[2] - z) < 14;
                if (!lit) fail(id + ": dark floor at station " + i);
            }
        // The walls close the room: no open block of either wall plane except the door.
        for (int wall : new int[] {b.wallA, b.wallB})
            for (int s = -8; s <= 8; s++)
                for (int y = b.floorY(wall) + 1; y < b.floorY(wall) + 12; y++) {
                    var c = b.at(b.blockX(wall, s), y, b.blockZ(wall, s));
                    if (c != null && c.kind() == BranchShape.Kind.AIR) fail(id + ": gap in wall at s=" + s);
                }
    }

    private static void basins(int count) {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        int[] found = new int[4];
        var results = IntStream.range(0, count).parallel().mapToObj(i -> {
            long seed = 1000 + i * 7L;
            var layout = Basin.cell(seed, i % 5 - 2, i % 3 - 1).layout(seed);
            boolean keepers = true;
            var branches = FallenBranches.plan(layout, keepers);
            List<String> problems = new ArrayList<>();
            int inhabited = 0;
            var shape = new BasinLayout.Shape();
            var column = new Terrain.Column();
            IntBinaryOperator land = (x, z) -> {
                Terrain.plan(layout, x, z, 70, 63, column);
                return column.walkTop();
            };
            for (int a = 0; a < branches.size(); a++) {
                var b = branches.get(a);
                var f = b.frame;
                if (f.inhabited()) inhabited++;
                if (!walks(b, land)) problems.add("a branch cannot be walked into from outside");
                for (int s = 0; s <= f.length(); s += 2) {
                    double x = f.px(s), z = f.pz(s);
                    if (Math.hypot(x - layout.treeX, z - layout.treeZ) < FallenBranches.TRUNK_CLEAR - 1) problems.add("near trunk");
                    if (layout.waterEdge(x, z, null) < 4) problems.add("over water");
                    if (layout.walkDistance(x, z) < 3) problems.add("on a path");
                    if (layout.nearVillage(x, z, 8)) problems.add("in town");
                    if (layout.nearLog(x, z, 2)) problems.add("on a log");
                    layout.shape(x, z, shape);
                    if (shape.u < layout.band(x, z, shape.hw)) problems.add("on the cliff");
                }
                for (int o = 0; o < a; o++)
                    if (Math.hypot(f.centreX() - branches.get(o).frame.centreX(), f.centreZ() - branches.get(o).frame.centreZ())
                            < FallenBranches.APART) problems.add("too close to another");
            }
            if (inhabited > 1) problems.add("two keepers");
            if (layout.village() == null && !branches.isEmpty() && inhabited != 1) problems.add("no keeper without a town");
            for (var b : FallenBranches.plan(layout, false)) if (b.frame.inhabited()) problems.add("a keeper with Generate Structures off");
            var again = FallenBranches.plan(layout, keepers);
            if (again.size() != branches.size()) problems.add("count differs between runs");
            else for (int a = 0; a < again.size(); a++)
                if (!again.get(a).blocks.equals(branches.get(a).blocks)) problems.add("blocks differ between runs");
            return new Object[] {branches.size(), problems.stream().distinct().toList(), seed, inhabited};
        }).toList();
        int withKeeper = 0;
        for (Object[] r : results) {
            found[(Integer) r[0]]++;
            if ((Integer) r[3] > 0) withKeeper++;
            for (Object p : (List<?>) r[1]) fail("seed " + r[2] + ": " + p);
        }
        System.out.println("basins=" + count + " branches0=" + found[0] + " 1=" + found[1] + " 2=" + found[2] + " 3=" + found[3]
            + " withKeeper=" + withKeeper);
        if (found[0] > count / 20) fail("basins without any branch: " + found[0] + " of " + count);
    }
}
