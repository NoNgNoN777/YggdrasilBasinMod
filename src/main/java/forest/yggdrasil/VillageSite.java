package forest.yggdrasil;

import java.util.*;

/**
 * Where the Rootbank village of a basin stands, or nothing. Pure planning like BasinLayout: the structure placement,
 * the terrain plan, the base-height hook and the offline tools all read the same result.
 *
 * A vanilla jigsaw start sits at the minimum corner of its chunk and keeps every piece inside a box of +-MAX_DIST
 * round the centre of the first piece, a few blocks from that corner. The pad is therefore centred on the chunk corner
 * and shaped as a squircle (|dx|^6 + |dz|^6 <= A^6) big enough to hold the box and its corners, with a blend ring
 * outside. The 25% roll comes from the seed before any search.
 */
public final class VillageSite {
    /** jigsaw max_distance_from_center of the structure. */
    static final int MAX_DIST = 64;
    /** Squircle half-size covering the jigsaw box, its corners and the offset of the first piece. */
    static final double A = (MAX_DIST + 6) * Math.pow(2, 1 / 6.0);
    static final int BLEND = 20;
    static final double CHANCE = .25;

    public final int chunkX, chunkZ;
    /** Pad centre (the start chunk corner) and the height of the pad's top block. */
    public final double x, z;
    public final int padY;
    /** Height range of the natural floor under the pad and blend ring. */
    final int relief;
    final boolean riverside;

    private VillageSite(int chunkX, int chunkZ, int padY, int relief, boolean riverside) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.x = chunkX * 16;
        this.z = chunkZ * 16;
        this.padY = padY;
        this.relief = relief;
        this.riverside = riverside;
    }

    static boolean rolls(long worldSeed, Basin basin) {
        return Noise.unit(Noise.hash(worldSeed ^ 0x56494C4CL, basin.gridX(), basin.gridZ())) < CHANCE;
    }

    static double measure(double dx, double dz) {
        double a = dx * dx, b = dz * dz;
        return Math.pow(a * a * a + b * b * b, 1 / 6.0);
    }

    /** Squircle distance of (px,pz) from the pad centre; up to A is the flat pad. */
    double pad(double px, double pz) {
        return measure(px - x, pz - z);
    }

    /** Whether (px,pz) lies on the pad, its blend ring, or within margin blocks of them. */
    boolean covers(double px, double pz, double margin) {
        double lim = A + BLEND + margin;
        return Math.abs(px - x) < lim && Math.abs(pz - z) < lim && pad(px, pz) < lim;
    }

    /** Terrain height after levelling: flat on the pad, easing back to y across the blend ring. */
    double level(double px, double pz, double y) {
        if (!covers(px, pz, 0)) return y;
        double m = pad(px, pz);
        if (m <= A) return padY;
        return padY + (y - padY) * Noise.smooth((m - A) / BLEND);
    }

    // ------------------------------------------------------------------ search

    private record Candidate(int chunkX, int chunkZ, Found found, double score) {}
    private record Found(int padY, int relief, boolean riverside) {}

    /** Best site in this basin, or null. A coarse scan ranks candidates; the winner must also pass a 2-block check. */
    static VillageSite search(BasinLayout L) {
        TreeShape t = L.tree();
        double outer = (A + BLEND) * Math.pow(2, 1 / 6.0);                 // farthest pad point from its centre
        double minTree = Math.max(160 + outer, TreeShape.TRUNK_R + t.groundReach + 20 + outer);
        List<Candidate> cands = new ArrayList<>();
        BasinLayout.Shape s = new BasinLayout.Shape();
        int cx0 = (int) Math.floor((L.basin.x() - L.extent) / 16), cx1 = (int) Math.floor((L.basin.x() + L.extent) / 16);
        int cz0 = (int) Math.floor((L.basin.z() - L.extent) / 16), cz1 = (int) Math.floor((L.basin.z() + L.extent) / 16);
        for (int cx = cx0; cx <= cx1; cx += 2) for (int cz = cz0; cz <= cz1; cz += 2) {
            double px = cx * 16, pz = cz * 16;
            double dt = Math.hypot(px - L.treeX, pz - L.treeZ);
            if (dt < minTree) continue;
            L.shape(px, pz, s);
            if (s.u < L.band(px, pz, s.hw) + A + BLEND) continue;
            if (measure(L.viewX - px, L.viewZ - pz) < A + BLEND + 4) continue;   // keep the viewpoint natural
            Found f = check(L, px, pz, 8);
            if (f == null) continue;
            double edge = dt - outer - TreeShape.TRUNK_R - t.groundReach;
            double score = f.relief * 3 + (f.riverside ? -100 : 0) + Math.min(walkway(L, px, pz), 200) * .2 + Math.abs(edge - 120) * .05;
            cands.add(new Candidate(cx, cz, f, score));
        }
        cands.sort(Comparator.comparingDouble(Candidate::score));
        for (Candidate c : cands) {
            Found f = check(L, c.chunkX * 16, c.chunkZ * 16, 2);
            if (f != null) return new VillageSite(c.chunkX, c.chunkZ, f.padY, f.relief, f.riverside);
        }
        return null;
    }

    /** Squircle distance from (x,z) to the nearest walkway vertex. walkDistance only sees 32 blocks, so walk them all. */
    private static double walkway(BasinLayout L, double x, double z) {
        double best = Double.POSITIVE_INFINITY;
        for (BasinLayout.Polyline w : L.walkways) for (int i = 0; i < w.n; i++)
            best = Math.min(best, measure(w.x[i] - x, w.z[i] - z));
        return best;
    }

    /** Every sample of pad and blend ring on plain dry floor, level within 8 blocks; null otherwise. */
    private static Found check(BasinLayout L, double x, double z, double step) {
        // Open meadows keep the sightline to the tree: nothing within 40 blocks of a walkway.
        if (L.openMeadow && walkway(L, x, z) < A + BLEND + 40) return null;
        BasinLayout.Shape s = new BasinLayout.Shape();
        double lo = 1e9, hi = -1e9, sum = 0;
        int n = 0;
        double lim = (A + BLEND) * 1.001;
        for (double dx = -lim; dx <= lim; dx += step) for (double dz = -lim; dz <= lim; dz += step) {
            double m = measure(dx, dz);
            if (m > A + BLEND) continue;
            double px = x + dx, pz = z + dz;
            L.shape(px, pz, s);
            if (s.u < L.band(px, pz, s.hw) + 8) return null;
            if (L.waterEdge(px, pz, null) < 4 || L.waterfallDistance(px, pz) < 40 || L.onRamp(px, pz, 8)) return null;
            double f = L.floorY(px, pz);
            if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) return null;
            lo = Math.min(lo, f);
            hi = Math.max(hi, f);
            if (m <= A) {
                sum += f;
                n++;
            }
        }
        if (n == 0 || hi - lo > 8) return null;
        boolean riverside = L.waterEdge(x, z, null) <= lim + 30;
        return new Found((int) Math.round(sum / n), (int) Math.round(hi - lo), riverside);
    }
}
