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
 *
 * When no walkway crosses the pad, a straight dirt link runs from the bell to the nearest walkway over dry floor,
 * bridging creeks. Rootbank is a river-port village: a site is used only when it has both that link (if needed) and a
 * dock on water close enough to walk to; otherwise the next candidate is tried, and a basin without one has no village.
 * Both paths are checked block by block on the planned terrain (BasinLayout.village answers null while the search runs,
 * so Terrain.plan does not recurse): no step along them is higher than one block, the way back up included.
 */
public final class VillageSite {
    /** jigsaw max_distance_from_center of the structure. */
    static final int MAX_DIST = 64;
    /** Squircle half-size covering the jigsaw box, its corners and the offset of the first piece. */
    static final double A = (MAX_DIST + 6) * Math.pow(2, 1 / 6.0);
    static final int BLEND = 20;
    static final double CHANCE = .25;
    /** How far beyond the blend ring a dock may be, and its longest pier. */
    static final int DOCK_REACH = 80, DOCK_LENGTH = 7;
    private static final double PATH_HALF = 1.6;

    /** Pier from the dry shore column (x,z) along the unit axis (ax,az), length blocks out over the water. */
    record Dock(int x, int z, int ax, int az, int length) {}

    /** Link to the walkway, or null when a walkway already crosses the pad. */
    final BasinLayout.Polyline link;
    /** Every village has its dock and the path leading to it. */
    final Dock dock;
    final BasinLayout.Polyline dockPath;

    public final int chunkX, chunkZ;
    /** Pad centre (the start chunk corner) and the height of the pad's top block. */
    public final double x, z;
    public final int padY;
    /** Height range of the natural floor under the pad and blend ring. */
    final int relief;
    final boolean riverside;

    private VillageSite(int chunkX, int chunkZ, int padY, int relief, boolean riverside, BasinLayout.Polyline link,
                        Dock dock, BasinLayout.Polyline dockPath) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.x = chunkX * 16;
        this.z = chunkZ * 16;
        this.padY = padY;
        this.relief = relief;
        this.riverside = riverside;
        this.link = link;
        this.dock = dock;
        this.dockPath = dockPath;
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

    /** Whether the column belongs to the 3-wide link or dock path. */
    boolean onPath(double px, double pz) {
        return pathDistance(px, pz) < PATH_HALF;
    }

    double pathDistance(double px, double pz) {
        double d = link == null ? Double.POSITIVE_INFINITY : link.distance(px, pz, null);
        return dockPath == null ? d : Math.min(d, dockPath.distance(px, pz, null));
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
        double outer = (A + BLEND) * Math.pow(2, 1 / 3.0);                 // farthest pad point from its centre: the diagonal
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
            double x = c.chunkX * 16, z = c.chunkZ * 16;
            Found f = check(L, x, z, 2);
            if (f == null) continue;
            BasinLayout.Polyline link = null;
            if (walkway(L, x, z) > A) {
                link = link(L, x, z);
                if (link == null) continue;
            }
            Dock dock = dock(L, x, z);
            if (dock == null) continue;
            BasinLayout.Polyline dockPath = line(x, z, dock.x() + .5, dock.z() + .5);
            return new VillageSite(c.chunkX, c.chunkZ, f.padY, f.relief, f.riverside, link, dock, dockPath);
        }
        return null;
    }

    private static BasinLayout.Polyline line(double ax, double az, double bx, double bz) {
        int n = Math.max(1, (int) Math.ceil(Math.hypot(bx - ax, bz - az) / 4));
        List<BasinLayout.P> pts = new ArrayList<>();
        for (int i = 0; i <= n; i++) pts.add(new BasinLayout.P(ax + (bx - ax) * i / n, az + (bz - az) * i / n));
        double[] w = new double[pts.size()];
        Arrays.fill(w, PATH_HALF);
        return new BasinLayout.Polyline(pts, w, 16);
    }

    /**
     * A straight walkable line from the pad centre to (bx,bz): plain floor outside the pad, creeks bridged, no pools,
     * and on the planned terrain no step between neighbouring columns higher than one block. endTop, unless NONE, is
     * the height the walk ends on (the dock deck covers the shore column).
     */
    private static boolean walkable(BasinLayout L, double x, double z, double bx, double bz, int endTop) {
        double len = Math.hypot(bx - x, bz - z);
        BasinLayout.Shape s = new BasinLayout.Shape();
        BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
        int water = 0;
        for (double d = 0; d <= len; d += 1) {
            double px = x + (bx - x) * d / len, pz = z + (bz - z) * d / len;
            if (measure(px - x, pz - z) <= A + BLEND) continue;
            L.shape(px, pz, s);
            if (s.u < L.band(px, pz, s.hw) + 3) return false;
            if (L.waterfallDistance(px, pz) < 16 || Math.hypot(px - L.treeX, pz - L.treeZ) < TreeShape.TRUNK_R + 30) return false;
            double f = L.floorY(px, pz);
            if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) return false;
            if (L.waterEdge(px, pz, pool) < 0) {
                if (pool[0] != null || ++water > 12) return false;
            } else water = 0;
        }
        // Heights, column by column. The blend ring eases smoothly into the pad, so the check starts outside it.
        Terrain.Column c = new Terrain.Column();
        c.asVillagePath = true;
        int ex = (int) Math.floor(bx), ez = (int) Math.floor(bz), lastX = Integer.MIN_VALUE, lastZ = 0, last = Terrain.NONE;
        for (double d = 0; ; d = Math.min(len, d + .5)) {
            double px = x + (bx - x) * d / len, pz = z + (bz - z) * d / len;
            int ix = (int) Math.floor(px), iz = (int) Math.floor(pz);
            if (ix != lastX || iz != lastZ) {
                lastX = ix;
                lastZ = iz;
                if (measure(ix + .5 - x, iz + .5 - z) <= A + BLEND) last = Terrain.NONE;
                else {
                    int top;
                    if (endTop != Terrain.NONE && ix == ex && iz == ez) top = endTop;
                    else {
                        Terrain.plan(L, ix, iz, 70, 63, c);
                        top = c.walkTop();
                    }
                    if (last != Terrain.NONE && Math.abs(top - last) > 1) return false;
                    last = top;
                }
            }
            if (d >= len) return true;
        }
    }

    /** The shortest walkable line to a dry walkway point, or null. Boardwalk points over water do not count. */
    private static BasinLayout.Polyline link(BasinLayout L, double x, double z) {
        List<double[]> targets = new ArrayList<>();
        BasinLayout.Shape s = new BasinLayout.Shape();
        for (BasinLayout.Polyline w : L.walkways) for (int i = 0; i < w.n; i += 3) {
            if (L.waterEdge(w.x[i], w.z[i], null) < 1) continue;
            L.shape(w.x[i], w.z[i], s);
            if (s.u < L.band(w.x[i], w.z[i], s.hw) + 3) continue;
            targets.add(new double[] {w.x[i], w.z[i], Math.hypot(w.x[i] - x, w.z[i] - z)});
        }
        targets.sort(Comparator.comparingDouble(t -> t[2]));
        for (double[] t : targets) {
            if (t[2] > 400) break;
            if (walkable(L, x, z, t[0], t[1], Terrain.NONE)) return line(x, z, t[0], t[1]);
        }
        return null;
    }

    /** The nearest axis-aligned pier into water at least 6 wide within DOCK_REACH of the blend ring, or null. */
    private static Dock dock(BasinLayout L, double x, double z) {
        Dock best = null;
        double bestGap = Double.POSITIVE_INFINITY;
        for (int angle = 0; angle < 360; angle += 3) {
            double ux = Math.cos(Math.toRadians(angle)), uz = Math.sin(Math.toRadians(angle)), edge = 0;
            while (measure(ux * edge, uz * edge) <= A + BLEND) edge++;
            for (double t = edge; t < edge + DOCK_REACH && t - edge < bestGap; t += 2) {
                double px = x + ux * t, pz = z + uz * t;
                if (L.waterEdge(px, pz, null) >= 0) continue;
                int ax = Math.abs(ux) >= Math.abs(uz) ? (ux > 0 ? 1 : -1) : 0, az = ax != 0 ? 0 : uz > 0 ? 1 : -1;
                Dock d = pier(L, (int) Math.floor(px), (int) Math.floor(pz), ax, az);
                if (d != null && walkable(L, x, z, d.x() + .5, d.z() + .5, L.waterY + 1)) {
                    best = d;
                    bestGap = t - edge;
                }
                break;
            }
        }
        return best;
    }

    private static boolean wet(BasinLayout L, int x, int z) {
        return L.waterEdge(x + .5, z + .5, null) < 0;
    }

    /** A pier through the water column (x,z): back up to the shore, measure the water ahead, keep to half of it. */
    private static Dock pier(BasinLayout L, int x, int z, int ax, int az) {
        int back = 0;
        while (wet(L, x, z)) {
            x -= ax;
            z -= az;
            if (++back > 20) return null;
        }
        int width = 0;
        while (width < 40 && wet(L, x + ax * (width + 1), z + az * (width + 1))) width++;
        if (width < 6) return null;
        int length = Math.min(DOCK_LENGTH, width / 2);
        for (int i = 0; i <= length; i++) for (int w = -1; w <= 1; w++) {
            int px = x + ax * i - az * w, pz = z + az * i + ax * w;
            if (i > 0 && !wet(L, px, pz)) return null;
            if (L.waterfallDistance(px + .5, pz + .5) < 20 || L.walkDistance(px + .5, pz + .5) < 4) return null;
        }
        return new Dock(x, z, ax, az, length);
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
