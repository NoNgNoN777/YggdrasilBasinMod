package forest.yggdrasil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the fallen branches of one basin lie: up to three on the open floor between the roots and the cliffs, their
 * thin ends pointing back at the trunk. Pure Java and drawn from its own hashes, so nothing else in the basin moves.
 */
final class FallenBranches {
    /** Branches are this far apart at least. */
    static final int APART = 110;
    /** No part of a branch comes nearer to the trunk than this: the canopy walk circles it at up to 97 blocks. */
    static final int TRUNK_CLEAR = 112;
    private static final int TRIES = 240;

    private record Key(BasinLayout layout, boolean keepers) {}
    private static final Map<Key, List<BranchShape>> CACHE = new ConcurrentHashMap<>();

    private FallenBranches() {}

    /** keepers is false in worlds without structures: every branch is bare then. */
    static List<BranchShape> of(BasinLayout layout, boolean keepers) {
        if (CACHE.size() > BasinLayout.MAX_CACHE_ENTRIES) CACHE.clear();
        return CACHE.computeIfAbsent(new Key(layout, keepers), k -> plan(k.layout(), k.keepers()));
    }

    static void clearCache() { CACHE.clear(); }

    static int cacheSize() { return CACHE.size(); }

    static List<BranchShape> plan(BasinLayout l, boolean keepers) {
        long seed = l.seed;
        int gx = l.basin.gridX(), gz = l.basin.gridZ();
        double roll = Noise.unit(Noise.hash(seed + 501, gx, gz));
        int wanted = roll < .30 ? 1 : roll < .75 ? 2 : 3;
        // One basin in four has a keeper; a basin without a town always does, so there is always someone to trade with.
        boolean keeper = keepers && (l.village() == null || Noise.unit(Noise.hash(seed + 503, gx, gz)) < .25);
        double reach = l.tree().groundReach;
        List<BranchShape> out = new ArrayList<>(wanted);
        List<int[]> centres = new ArrayList<>(wanted);
        var shape = new BasinLayout.Shape();
        for (int k = 0; k < TRIES && out.size() < wanted; k++) {
            boolean inhabited = keeper && out.isEmpty();
            double angle = Noise.unit(Noise.hash(seed + 505, gx, k, gz)) * Math.PI * 2;
            double distance = reach + 30 + Noise.unit(Noise.hash(seed + 507, gx, k, gz)) * 420;
            int cx = (int) Math.floor(l.treeX + Math.cos(angle) * distance);
            int cz = (int) Math.floor(l.treeZ + Math.sin(angle) * distance);
            boolean apart = true;
            for (int[] c : centres) if (Math.hypot(c[0] - cx, c[1] - cz) < APART) { apart = false; break; }
            if (!apart) continue;
            // The thin end points back at the trunk, give or take 35 degrees.
            double yaw = Math.atan2(l.treeZ - cz, l.treeX - cx) + (Noise.unit(Noise.hash(seed + 509, gx, k, gz)) - .5) * 1.2;
            BranchShape.Frame frame = BranchShape.frame(Noise.hash(seed + 511, cx, cz), cx, cz, yaw, inhabited);
            if (!fits(l, frame, shape)) continue;
            int[] ground = new int[BranchShape.POINTS];
            for (int i = 0; i < ground.length; i++) ground[i] = l.floorY(frame.sampleX(i) + .5, frame.sampleZ(i) + .5);
            if (BranchShape.relief(ground) > BranchShape.MAX_RELIEF) continue;
            BranchShape branch = BranchShape.lay(frame, BranchShape.Variant.BASIN, ground);
            if (branch == null) continue;
            out.add(branch);
            centres.add(new int[] {cx, cz});
        }
        return List.copyOf(out);
    }

    /** Whether the ground under the whole branch, crown, arms and the way in included, is free of everything else in the basin. */
    private static boolean fits(BasinLayout l, BranchShape.Frame f, BasinLayout.Shape s) {
        for (int i = -BranchShape.FRONT - 1; i <= f.length() + 4; i += 3)
            for (int w = -9; w <= 9; w += 3) {
                int station = Math.max(0, Math.min(f.length(), i));
                double x = f.px(station) + f.dx() * (i - station) - f.dz() * w;
                double z = f.pz(station) + f.dz() * (i - station) + f.dx() * w;
                if (!free(l, x, z, s)) return false;
            }
        return true;
    }

    private static boolean free(BasinLayout l, double x, double z, BasinLayout.Shape s) {
        if (Math.hypot(x - l.treeX, z - l.treeZ) < TRUNK_CLEAR) return false;
        l.shape(x, z, s);
        if (s.u < l.band(x, z, s.hw) + 12) return false;
        if (l.waterEdge(x, z, null) < 8 || l.walkDistance(x, z) < 5) return false;
        if (l.waterfallDistance(x, z) < 40 || l.onRamp(x, z, 8) || l.nearVillage(x, z, 24)) return false;
        if (l.nearBoulder(x, z, 3) || l.nearBridge(x, z, 4) || l.nearLog(x, z, 8) || l.nearLanding(x, z, 16)) return false;
        double floor = l.floorY(x, z);
        return l.ringWall(x, z, floor) == Double.NEGATIVE_INFINITY && !(l.fan(x, z, 90, floor) > floor + .5);
    }

    /** Whether (x,z) is within margin blocks of any planned branch; small trees and flowers keep off it. */
    static boolean near(List<BranchShape> branches, double x, double z, double margin) {
        for (BranchShape b : branches) {
            if (x < b.minX - margin || x > b.maxX + 1 + margin || z < b.minZ - margin || z > b.maxZ + 1 + margin) continue;
            BranchShape.Frame f = b.frame;
            for (int i = 0; i <= f.length(); i += 2)
                if (Math.hypot(x - f.px(i), z - f.pz(i)) < b.radius(i) + margin) return true;
        }
        return false;
    }
}
