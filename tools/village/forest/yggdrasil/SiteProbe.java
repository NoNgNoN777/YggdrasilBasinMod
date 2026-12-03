package forest.yggdrasil;

import java.util.*;

/**
 * Prototype of the Rootbank village site search on the real basin layouts (fake biomes from Preview).
 *
 * The village start is the minimum corner of a chunk, as in vanilla jigsaw starts, and jigsaw keeps every piece inside
 * a box of +-MAX_DIST round the start piece's centre (a few blocks from the corner). The pad is therefore a squircle
 * (|dx|^6 + |dz|^6 <= A^6) large enough to cover that box with a margin, plus a blend ring. The 25% roll is made from
 * the seed before any search. A coarse 8-block scan picks candidates; the winner is checked again every 2 blocks.
 *
 * usage: SiteProbe seed span
 */
public class SiteProbe {
    static final int MAX_DIST = 64;                                   // jigsaw max_distance_from_center
    static final double A = (MAX_DIST + 6) * Math.pow(2, 1 / 6.0);    // squircle half-size covering the box corners (78.6)
    static final int BLEND = 20;
    static final double CHANCE = .25;

    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]);
        int span = Integer.parseInt(a[1]);
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        int basins = 0, rolled = 0, sites = 0, riverside = 0, meadowSkips = 0, fineFails = 0;
        long nanos = 0, worst = 0;
        double relief = 0;
        for (int gx = -span; gx <= span; gx++) for (int gz = -span; gz <= span; gz++) {
            BasinLayout L = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
            basins++;
            // Roll first: three basins in four never pay for a search.
            if (Noise.unit(Noise.hash(seed + 261, L.basin.gridX(), L.basin.gridZ())) >= CHANCE) continue;
            rolled++;
            long t0 = System.nanoTime();
            Result r = site(L);
            long dt = System.nanoTime() - t0;
            nanos += dt;
            worst = Math.max(worst, dt);
            if (r == null) continue;
            sites++;
            relief += r.relief;
            fineFails += r.fineRejects;
            if (r.riverside) riverside++;
            if (L.openMeadow) meadowSkips++;
        }
        System.out.printf(Locale.ROOT, "seed %d: basins=%d rolled=%d villages=%d (1 per %.1f basins) riverside=%d openMeadow=%d meanRelief=%.1f coarseWinnersRejectedByFineCheck=%d search avg %.0f ms worst %.0f ms%n",
            seed, basins, rolled, sites, sites == 0 ? 0 : (double) basins / sites, riverside, meadowSkips, sites == 0 ? 0 : relief / sites, fineFails,
            rolled == 0 ? 0 : nanos / 1e6 / rolled, worst / 1e6);
    }

    static final class Result {
        int chunkX, chunkZ, padY, relief, fineRejects;
        double x, z, creek, walk, treeEdge;
        boolean riverside;
    }

    static double pad(double dx, double dz) {
        return Math.pow(Math.pow(Math.abs(dx), 6) + Math.pow(Math.abs(dz), 6), 1 / 6.0);
    }

    /** Best site, or null. Candidates are chunk corners; the pad is centred on the corner. */
    static Result site(BasinLayout L) {
        TreeShape t = L.tree();
        double outer = (A + BLEND) * Math.pow(2, 1 / 6.0);           // farthest pad point from its centre (diagonal)
        double minTreeCentre = TreeShape.TRUNK_R + t.groundReach + 20 + outer;
        List<Result> cands = new ArrayList<>();
        BasinLayout.Shape s = new BasinLayout.Shape();
        int cx0 = (int) Math.floor((L.basin.x() - L.extent) / 16), cx1 = (int) Math.floor((L.basin.x() + L.extent) / 16);
        int cz0 = (int) Math.floor((L.basin.z() - L.extent) / 16), cz1 = (int) Math.floor((L.basin.z() + L.extent) / 16);
        for (int cx = cx0; cx <= cx1; cx += 2) for (int cz = cz0; cz <= cz1; cz += 2) {
            double x = cx * 16, z = cz * 16;
            double dt = Math.hypot(x - L.treeX, z - L.treeZ);
            if (dt < Math.max(160 + outer, minTreeCentre)) continue;
            L.shape(x, z, s);
            if (s.u < L.band(x, z, s.hw) + A + BLEND) continue;
            Result r = check(L, x, z, 8);
            if (r == null) continue;
            r.chunkX = cx;
            r.chunkZ = cz;
            r.treeEdge = dt - outer - TreeShape.TRUNK_R - t.groundReach;
            cands.add(r);
        }
        cands.sort(Comparator.comparingDouble(SiteProbe::score));
        int rejects = 0;
        for (Result r : cands) {
            Result fine = check(L, r.x, r.z, 2);
            if (fine == null) { rejects++; continue; }
            fine.chunkX = r.chunkX;
            fine.chunkZ = r.chunkZ;
            fine.treeEdge = r.treeEdge;
            fine.fineRejects = rejects;
            return fine;
        }
        return null;
    }

    static double score(Result r) {
        return r.relief * 3 + (r.riverside ? -100 : 0) + Math.min(r.walk, 200) * .2 + Math.abs(r.treeEdge - 120) * .05;
    }

    /** Every sample of the pad and its blend ring on plain dry floor, level within 8 blocks over the whole area. */
    static Result check(BasinLayout L, double x, double z, double step) {
        BasinLayout.Shape s = new BasinLayout.Shape();
        double lo = 1e9, hi = -1e9, sum = 0;
        int n = 0;
        double lim = (A + BLEND) * 1.13;
        double minWalk = Double.POSITIVE_INFINITY;
        for (double dx = -lim; dx <= lim; dx += step) for (double dz = -lim; dz <= lim; dz += step) {
            double m = pad(dx, dz);
            if (m > A + BLEND) continue;
            double px = x + dx, pz = z + dz;
            L.shape(px, pz, s);
            if (s.u < L.band(px, pz, s.hw) + 8) return null;
            if (L.waterEdge(px, pz, null) < 4 || L.waterfallDistance(px, pz) < 40 || L.onRamp(px, pz, 8)) return null;
            double f = L.floorY(px, pz);
            if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) return null;
            minWalk = Math.min(minWalk, L.walkDistance(px, pz));
            lo = Math.min(lo, f);
            hi = Math.max(hi, f);
            if (m <= A) { sum += f; n++; }
        }
        if (hi - lo > 8) return null;
        // Open meadows keep the sightline to the tree: no village within 40 blocks of a walkway.
        // walkDistance only sees 32 blocks, so measure from the walkway vertices in pad space.
        if (L.openMeadow)
            for (BasinLayout.Polyline w : L.walkways) for (int i = 0; i < w.n; i++)
                if (pad(w.x[i] - x, w.z[i] - z) < A + BLEND + 40) return null;
        Result r = new Result();
        r.x = x;
        r.z = z;
        r.padY = (int) Math.round(sum / Math.max(1, n));
        r.relief = (int) Math.round(hi - lo);
        r.creek = L.waterEdge(x, z, null);
        r.walk = L.walkDistance(x, z);
        if (r.walk == Double.POSITIVE_INFINITY) r.walk = minWalk;
        r.riverside = r.creek <= (A + BLEND) * 1.13 + 30;
        return r;
    }
}
