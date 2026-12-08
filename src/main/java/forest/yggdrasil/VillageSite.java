package forest.yggdrasil;

import java.util.*;

/**
 * Where the Rootbank village of a basin stands, or nothing. Pure planning like BasinLayout: the structure placement,
 * the terrain plan, the base-height hook and the offline tools all read the same result.
 *
 * The structure's start jigsaw is the bell column of the plaza, so the village is centred on the chunk corner. Its
 * layout is fixed (tools/village/templates.py): a plaza and four arms in a pinwheel, no lot reaching further than
 * REACH_ALONG along an arm and REACH_ACROSS beside it. The pad is a squircle (|dx|^6 + |dz|^6 <= A^6) that holds
 * those corners, with a blend ring outside. The roll comes from the seed before any search.
 *
 * When no walkway crosses the pad, a dirt link runs down an arm street and on to the nearest walkway over dry floor,
 * bridging creeks. Rootbank is a river-port village: a site is used only when it has both that link (if needed) and a
 * dock on water close enough to walk to; otherwise the next candidate is tried, and a basin without one has no village.
 * Both paths are checked block by block on the planned terrain (BasinLayout.village answers null while the search runs,
 * so Terrain.plan does not recurse): no step along them is higher than one block, the way back up included.
 */
public final class VillageSite {
    /** Farthest a building reaches from the bell along an arm, and to the side of it (templates.pad_reach). */
    static final int REACH_ALONG = 49, REACH_ACROSS = 15;
    /** Squircle half-size of the flat pad. */
    static final double A = 52;
    static final int BLEND = 20;
    static final double CHANCE = .65;
    /** How far beyond the blend ring a dock may be, and its longest pier. */
    static final int DOCK_REACH = 80, DOCK_LENGTH = 7;
    private static final double PATH_HALF = 1.6;

    /** Pier from the dry shore column (x,z) along the unit axis (ax,az), length blocks out over the water. */
    record Dock(int x, int z, int ax, int az, int length) {}

    /** Link to the walkway, or null when a walkway already crosses the pad. */
    final BasinLayout.Polyline link;
    /** Every village has its dock, the path leading to it and the widened stretch of river the dock stands on. */
    final Dock dock;
    final BasinLayout.Polyline dockPath;
    final BasinLayout.Polyline harbour;
    final int portCreek, portSegment;
    private OldLandingPlan.Result landing;
    synchronized OldLandingPlan.Result landing(BasinLayout layout) {
        if (landing == null) landing = OldLandingPlan.survey(layout, this);
        return landing;
    }

    public final int chunkX, chunkZ;
    /** Pad centre (the start chunk corner) and the height of the pad's top block. */
    public final double x, z;
    public final int padY;
    /** Height range of the natural floor under the pad and blend ring. */
    final int relief;
    final boolean riverside;

    private VillageSite(int chunkX, int chunkZ, int padY, int relief, boolean riverside, BasinLayout.Polyline link,
                        Port port, BasinLayout.Polyline dockPath) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.x = chunkX * 16;
        this.z = chunkZ * 16;
        this.padY = padY;
        this.relief = relief;
        this.riverside = riverside;
        this.link = link;
        this.dock = port.dock();
        this.harbour = port.harbour();
        this.portCreek = port.creek();
        this.portSegment = port.segment();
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
        return Math.min(d, dockPath.distance(px, pz, null));
    }

    /** Whether (px,pz) lies in the widened river, on its banks, or within margin blocks of them. */
    boolean nearHarbour(double px, double pz, double margin) {
        return BasinLayout.edge(harbour, px, pz) < 5 + margin;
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
        // Neighbouring candidates ask about the same creek stretches; what does not depend on the site is kept.
        Map<Long, Boolean> ground = new HashMap<>();
        Map<Long, Optional<Dock>> piers = new HashMap<>();
        for (Candidate c : cands) {
            double x = c.chunkX * 16, z = c.chunkZ * 16;
            Found f = check(L, x, z, 2);
            if (f == null) continue;
            BasinLayout.Polyline link = null;
            if (walkway(L, x, z) > A) {
                link = link(L, x, z);
                if (link == null) continue;
            }
            Port port = port(L, x, z, link, ground, piers);
            if (port == null) continue;
            // The widened river may now lie under the link: it must still walk.
            if (link != null && !walkable(L, x, z, link.x[link.n - 1], link.z[link.n - 1], Terrain.NONE, port.harbour())) continue;
            BasinLayout.Polyline dockPath = route(x, z, port.dock().x() + .5, port.dock().z() + .5);
            return new VillageSite(c.chunkX, c.chunkZ, f.padY, f.relief, f.riverside, link, port, dockPath);
        }
        return null;
    }

    /** Where a path to (bx,bz) leaves the pad: the end of the arm street that points most nearly that way. */
    static double[] gate(double x, double z, double bx, double bz) {
        double dx = bx - x, dz = bz - z;
        return Math.abs(dx) >= Math.abs(dz) ? new double[] {x + .5 + Math.copySign(A, dx), z + .5}
            : new double[] {x + .5, z + .5 + Math.copySign(A, dz)};
    }

    /** The path from the bell along an arm street to the pad edge, then straight to (bx,bz). */
    private static BasinLayout.Polyline route(double x, double z, double bx, double bz) {
        double[] g = gate(x, z, bx, bz);
        List<BasinLayout.P> pts = new ArrayList<>();
        segment(pts, x + .5, z + .5, g[0], g[1]);
        segment(pts, g[0], g[1], bx, bz);
        pts.add(new BasinLayout.P(bx, bz));
        double[] w = new double[pts.size()];
        Arrays.fill(w, PATH_HALF);
        return new BasinLayout.Polyline(pts, w, 16);
    }

    /** Points every 4 blocks or less from a up to, but not including, b. */
    private static void segment(List<BasinLayout.P> pts, double ax, double az, double bx, double bz) {
        int n = Math.max(1, (int) Math.ceil(Math.hypot(bx - ax, bz - az) / 4));
        for (int i = 0; i < n; i++) pts.add(new BasinLayout.P(ax + (bx - ax) * i / n, az + (bz - az) * i / n));
    }

    /**
     * A straight walkable line from the pad's gate to (bx,bz): plain floor outside the pad, creeks bridged, no pools,
     * and on the planned terrain no step between neighbouring columns higher than one block. endTop, unless NONE, is
     * the height the walk ends on (the dock deck covers the shore column).
     */
    private static boolean walkable(BasinLayout L, double x, double z, double bx, double bz, int endTop,
                                    BasinLayout.Polyline harbour) {
        double[] g = gate(x, z, bx, bz);
        double len = Math.hypot(bx - g[0], bz - g[1]);
        BasinLayout.Shape s = new BasinLayout.Shape();
        BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
        int water = 0;
        for (double d = 0; d <= len; d += 1) {
            double px = g[0] + (bx - g[0]) * d / len, pz = g[1] + (bz - g[1]) * d / len;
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
        c.trialHarbour = harbour;
        int ex = (int) Math.floor(bx), ez = (int) Math.floor(bz), lastX = Integer.MIN_VALUE, lastZ = 0, last = Terrain.NONE;
        // Fine steps, so a corner the line only clips is checked too.
        for (double d = 0; ; d = Math.min(len, d + .25)) {
            double px = g[0] + (bx - g[0]) * d / len, pz = g[1] + (bz - g[1]) * d / len;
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
            if (walkable(L, x, z, t[0], t[1], Terrain.NONE, null)) return route(x, z, t[0], t[1]);
        }
        return null;
    }

    /** Half width of the river where it opens out in front of the dock, and the creek points (3 blocks apart) either
     *  side of its middle that stay full width and that ease back to the creek's own width. */
    static final double PORT_HALF = 8;
    private static final int PORT_FLAT = 6, PORT_EASE = 10;

    /** A river port: the widened stretch of creek, the pier on the village side of it and the path from the pad. */
    private record Port(BasinLayout.Polyline harbour, Dock dock, int creek, int segment) {}

    /** The nearest creek stretch within DOCK_REACH of the blend ring that can open into a port, or null. */
    private static Port port(BasinLayout L, double x, double z, BasinLayout.Polyline link,
                             Map<Long, Boolean> ground, Map<Long, Optional<Dock>> piers) {
        record Spot(BasinLayout.Polyline creek, int number, int i, double m) {}
        List<Spot> spots = new ArrayList<>();
        for (int number = 0; number < L.creeks.size(); number++) {
            BasinLayout.Polyline creek = L.creeks.get(number);
            for (int i = PORT_EASE + 2; i < creek.n - PORT_EASE - 2; i += 3) {
                double m = measure(creek.x[i] - x, creek.z[i] - z);
                if (m >= A + BLEND + PORT_HALF + 5 && m <= A + BLEND + DOCK_REACH) spots.add(new Spot(creek, number, i, m));
            }
        }
        spots.sort(Comparator.comparingDouble(Spot::m));
        for (Spot spot : spots) {
            BasinLayout.Polyline c = spot.creek;
            int i = spot.i;
            BasinLayout.Polyline harbour = widen(c, i);
            long key = (long) spot.number << 32 | i;
            if (!clearOfPad(L, harbour, x, z) || !ground.computeIfAbsent(key, k -> open(L, harbour))) continue;
            // The pier stands on the bank facing the village and points back across the water, along an axis.
            double tx = c.x[i + 2] - c.x[i - 2], tz = c.z[i + 2] - c.z[i - 2], len = Math.hypot(tx, tz);
            if (len == 0) continue;
            double nx = -tz / len, nz = tx / len;
            if (nx * (x - c.x[i]) + nz * (z - c.z[i]) < 0) { nx = -nx; nz = -nz; }
            int ax = Math.abs(nx) >= Math.abs(nz) ? (nx > 0 ? -1 : 1) : 0, az = ax != 0 ? 0 : nz > 0 ? -1 : 1;
            Dock d = piers.computeIfAbsent(key * 9 + (ax + 1) * 3 + az + 1,
                k -> Optional.ofNullable(pier(L, harbour, (int) Math.floor(c.x[i]), (int) Math.floor(c.z[i]), ax, az))).orElse(null);
            if (d != null && walkable(L, x, z, d.x() + .5, d.z() + .5, L.waterY + 1, harbour)
                    && clearOfTurning(d, link) && clearOfTurning(d, route(x, z, d.x() + .5, d.z() + .5))) return new Port(harbour, d, spot.number, i);
        }
        return null;
    }

    private static BasinLayout.Polyline widen(BasinLayout.Polyline c, int i) {
        List<BasinLayout.P> pts = new ArrayList<>();
        double[] w = new double[2 * PORT_EASE + 1];
        for (int k = -PORT_EASE; k <= PORT_EASE; k++) {
            pts.add(new BasinLayout.P(c.x[i + k], c.z[i + k]));
            double full = Noise.smooth((double) (PORT_EASE - Math.abs(k)) / (PORT_EASE - PORT_FLAT));
            w[k + PORT_EASE] = c.w[i + k] + (PORT_HALF - c.w[i + k]) * full;
        }
        return new BasinLayout.Polyline(pts, w, 24);
    }

    /** Whether the widened stretch and its banks stay off the pad at (x,z) and its blend ring. */
    private static boolean clearOfPad(BasinLayout L, BasinLayout.Polyline harbour, double x, double z) {
        for (int k = 0; k < harbour.n; k++)
            for (double dx = -PORT_HALF - 5; dx <= PORT_HALF + 5; dx += 2.5) for (double dz = -PORT_HALF - 5; dz <= PORT_HALF + 5; dz += 2.5) {
                double px = harbour.x[k] + dx, pz = harbour.z[k] + dz;
                if (measure(px - x, pz - z) < A + BLEND + 1 && BasinLayout.edge(harbour, px, pz) <= 5) return false;
            }
        return true;
    }

    /** Whether the widened stretch and its banks lie on plain dry floor clear of every other feature. */
    private static boolean open(BasinLayout L, BasinLayout.Polyline harbour) {
        BasinLayout.Shape s = new BasinLayout.Shape();
        BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
        for (int k = 0; k < harbour.n; k++)
            for (double dx = -PORT_HALF - 5; dx <= PORT_HALF + 5; dx += 2.5) for (double dz = -PORT_HALF - 5; dz <= PORT_HALF + 5; dz += 2.5) {
                double px = harbour.x[k] + dx, pz = harbour.z[k] + dz;
                if (BasinLayout.edge(harbour, px, pz) > 5) continue;
                if (measure(px - L.viewX, pz - L.viewZ) < 10) return false;
                L.shape(px, pz, s);
                if (s.u < L.band(px, pz, s.hw) + 4) return false;
                if (L.waterfallDistance(px, pz) < 26 || L.onRamp(px, pz, 4) || Math.hypot(px - L.treeX, pz - L.treeZ) < TreeShape.TRUNK_R + 40) return false;
                double f = L.floorY(px, pz);
                if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) return false;
                if (L.waterEdge(px, pz, pool) < 4 && pool[0] != null) return false;   // ponds and lakes keep their own shores
            }
        return true;
    }

    /** Whether path (which may be null) leaves the boat's turning water beyond the pier head free of its bridge. */
    private static boolean clearOfTurning(Dock d, BasinLayout.Polyline path) {
        if (path == null) return true;
        for (int i = d.length() + 1; i <= d.length() + TURN; i++) for (int w = -TURN / 2; w < TURN / 2; w++) {
            int x = d.x() + d.ax() * i - d.az() * w, z = d.z() + d.az() * i + d.ax() * w;
            if (path.distance(x + .5, z + .5, null) < PATH_HALF) return false;
        }
        return true;
    }

    private static boolean wet(BasinLayout L, BasinLayout.Polyline harbour, int x, int z) {
        return Math.min(L.waterEdge(x + .5, z + .5, null), BasinLayout.edge(harbour, x + .5, z + .5)) < 0;
    }

    /** A pier from the harbour's middle: back up to the shore, measure the water ahead, keep room to turn a boat. */
    private static Dock pier(BasinLayout L, BasinLayout.Polyline harbour, int x, int z, int ax, int az) {
        int back = 0;
        while (wet(L, harbour, x, z)) {
            x -= ax;
            z -= az;
            if (++back > 20) return null;
        }
        int width = 0;
        while (width < 40 && wet(L, harbour, x + ax * (width + 1), z + az * (width + 1))) width++;
        if (width < 12) return null;
        int length = Math.min(DOCK_LENGTH, width - 7);
        Terrain.Column turning = new Terrain.Column();
        turning.trialHarbour = harbour;
        // The pier itself over water, and TURN x TURN of open water beyond its head.
        for (int i = 0; i <= length + TURN; i++) for (int w = i <= length ? -1 : -TURN / 2; w <= (i <= length ? 1 : TURN / 2 - 1); w++) {
            int px = x + ax * i - az * w, pz = z + az * i + ax * w;
            if (i > 0 && !wet(L, harbour, px, pz)) return null;
            if (i <= length && L.walkDistance(px + .5, pz + .5) < 4) return null;
            if (i > length) {
                Terrain.plan(L, px, pz, 70, 63, turning);
                if (turning.deck != Terrain.NONE || turning.water == Terrain.NONE || turning.water - turning.y < 2) return null;
            }
        }
        return new Dock(x, z, ax, az, length);
    }

    static final int TURN = 6;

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
