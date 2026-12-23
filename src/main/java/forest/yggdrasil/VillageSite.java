package forest.yggdrasil;

import java.util.*;

/**
 * Where the Rootbank village of a basin stands, or nothing. Pure planning like BasinLayout: the structure placement,
 * the terrain plan, the base-height hook and the offline tools all read the same result.
 *
 * The structure's start jigsaw is the bell column of the plaza, so the village is centred on the chunk corner. Its
 * layout is fixed for each town size (tools/village/templates.py): a plaza and four arms in a pinwheel, no lot
 * reaching further than reachAlong along an arm and reachAcross beside it. The pad is a squircle
 * (|dx|^6 + |dz|^6 <= a^6) that holds those corners, with a blend ring outside. The roll comes from the seed before
 * any search. Which sizes a basin may try, and the roll, come from the world's Rules (older worlds keep LEGACY).
 *
 * When no walkway crosses the pad, a dirt link runs down an arm street and on to the nearest walkway over dry floor,
 * bridging creeks. Rootbank is a river-port village: a site is used only when it has both that link (if needed) and a
 * dock on water close enough to walk to; otherwise the next candidate is tried, and a basin without one has no village.
 * Both paths are checked block by block on the planned terrain (BasinLayout.village answers null while the search runs,
 * so Terrain.plan does not recurse): no step along them is higher than one block, the way back up included.
 */
public final class VillageSite {
    /**
     * Town sizes: squircle half-size a of the flat pad, the farthest a building reaches from the bell along an arm and
     * beside it (templates.pad_reach), and the jigsaw structure that builds it.
     */
    enum Size {
        MARKET(52, 49, 15, "rootbank_village"), CRAFT(64, 60, 15, "rootbank_town"), PORT(76, 71, 15, "rootbank_port");
        final double a;
        final int reachAlong, reachAcross;
        final String structure;
        Size(double a, int reachAlong, int reachAcross, String structure) {
            this.a = a;
            this.reachAlong = reachAlong;
            this.reachAcross = reachAcross;
            this.structure = structure;
        }
    }

    /**
     * How towns are placed in a world: the village roll, the sizes largest first, and how often each size is the one a
     * basin aims for. A basin rolls its aim from the seed, then falls back to smaller sizes when that one does not fit.
     */
    record Rules(String id, double chance, List<Size> sizes, double[] aims, boolean riverNetwork, int landingReach, double ruinChance, boolean reborn) {
        /** Worlds born before 0.9.4: the 0.8.x towns, so their unexplored basins still match what was planned. */
        static final Rules LEGACY = new Rules("0.8.2", .65, List.of(Size.MARKET), new double[] {1}, false, 16, 0, false);
        /**
         * riverNetwork: an old landing may be reached through any creek, the pond or the lake, at any root arch.
         * landingReach: how far from a root arch the landing's turning water may lie (the arch stays in plain view).
         * ruinChance: the share of basins without a town that roll an abandoned landing, where one fits.
         */
        static final Rules TOWNS = new Rules("0.9.4", .90, List.of(Size.PORT, Size.CRAFT, Size.MARKET), new double[] {.40, .35, .25}, true, 16, .78, false);
        /** Worlds born with 1.3: the 0.9.4 plan to the block, built in the new Rootbank style (structures rootbank2_*). */
        static final Rules REBORN = new Rules("1.3.0", TOWNS.chance, TOWNS.sizes, TOWNS.aims, TOWNS.riverNetwork,
            TOWNS.landingReach, TOWNS.ruinChance, true);

        /** The sizes basin tries, largest first: its aim, then every smaller size. */
        List<Size> tried(long worldSeed, Basin basin) {
            double u = Noise.unit(Noise.hash(worldSeed ^ 0x53495A45L, basin.gridX(), basin.gridZ())), sum = 0;
            for (int i = 0; i < sizes.size(); i++) {
                sum += aims[i];
                if (u < sum || i == sizes.size() - 1) return sizes.subList(i, sizes.size());
            }
            throw new AssertionError();
        }

        /** Offline tools: the rules named by the system property yggdrasil.rules ("0.9.4" or "1.3.0"), LEGACY otherwise. */
        static Rules fromProperty() {
            String id = System.getProperty("yggdrasil.rules");
            return REBORN.id.equals(id) ? REBORN : TOWNS.id.equals(id) ? TOWNS : LEGACY;
        }
    }

    static final int BLEND = 20;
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
    /** The basin this town was planned in. */
    private final BasinLayout layout;
    private volatile List<BasinLayout.Polyline> bays;
    private OldLandingPlan.Result landing;
    synchronized OldLandingPlan.Result landing(BasinLayout layout) {
        if (landing == null) landing = OldLandingPlan.survey(layout, this);
        return landing;
    }

    public final int chunkX, chunkZ;
    /** Town size, and its pad half-size. */
    final Size size;
    final double a;
    /** Pad centre (the start chunk corner) and the height of the pad's top block. */
    public final double x, z;
    public final int padY;
    /** Height range of the natural floor under the pad and blend ring. */
    final int relief;
    final boolean riverside;

    private VillageSite(BasinLayout layout, Size size, int chunkX, int chunkZ, int padY, int relief, boolean riverside,
                        BasinLayout.Polyline link, Port port, BasinLayout.Polyline dockPath) {
        this.layout = layout;
        this.size = size;
        this.a = size.a;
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

    /** Whether a basin without a town rolls an abandoned landing; from the seed alone, never from other basins. */
    static boolean rollsRuin(long worldSeed, Basin basin, Rules rules) {
        return Noise.unit(Noise.hash(worldSeed ^ 0x5255494EL, basin.gridX(), basin.gridZ())) < rules.ruinChance();
    }

    static boolean rolls(long worldSeed, Basin basin, Rules rules) {
        return Noise.unit(Noise.hash(worldSeed ^ 0x56494C4CL, basin.gridX(), basin.gridZ())) < rules.chance();
    }

    static double measure(double dx, double dz) {
        double a = dx * dx, b = dz * dz;
        return Math.pow(a * a * a + b * b * b, 1 / 6.0);
    }

    /** Squircle distance of (px,pz) from the pad centre; up to a is the flat pad. */
    double pad(double px, double pz) {
        return measure(px - x, pz - z);
    }

    /** Whether (px,pz) lies on the pad, its blend ring, or within margin blocks of them. */
    boolean covers(double px, double pz, double margin) {
        double lim = a + BLEND + margin;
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

    /** Whether (px,pz) lies in the widened river or a turning bay, on its banks, or within margin blocks of them. */
    boolean nearHarbour(double px, double pz, double margin) {
        return portEdge(px, pz) < 5 + margin;
    }

    /** Signed distance to the nearest edge of the harbour or a turning bay; negative in the water. */
    double portEdge(double px, double pz) {
        double e = BasinLayout.edge(harbour, px, pz);
        for (BasinLayout.Polyline bay : bays()) e = Math.min(e, BasinLayout.edge(bay, px, pz));
        return e;
    }

    // ------------------------------------------------------------------ turning bays (0.9.4)

    /** Fine checks a pad bigger than the market's gets over the ranked candidates before the search moves on. */
    static final int BIG_ATTEMPTS = 80;

    /** At most this many bays per town. */
    static final int MAX_BAYS = 2;

    /**
     * Creeks are a block deep, so a boat can turn only in the pond, the lake or a harbour. Under the 0.9.4 rules the
     * creek nearest a root arch opens into a bay like the harbour, so an old landing can be reached there. Planned from
     * the basin's shape alone (never from Terrain.plan, which reads the bays), the arches nearest the dock first; arches
     * by a pond or the lake have deep water already. Empty under the older rules.
     */
    List<BasinLayout.Polyline> bays() {
        List<BasinLayout.Polyline> b = bays;
        // No lock: a caller may already hold the basin layout's monitor, and the landing survey holds this town's while
        // it reads the layout, so taking this one here could deadlock. The plan is the same every time it is computed.
        if (b == null) bays = b = planBays();
        return b;
    }

    private List<BasinLayout.Polyline> planBays() {
        if (!layout.rules.riverNetwork()) return List.of();
        int reach = layout.rules.landingReach();
        List<TreeShape.Root> roots = new ArrayList<>(layout.tree().roots);
        roots.sort(Comparator.comparingDouble(r -> Math.hypot(r.archX() - dock.x(), r.archZ() - dock.z())));
        List<BasinLayout.Polyline> out = new ArrayList<>();
        BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
        for (TreeShape.Root root : roots) {
            if (out.size() >= MAX_BAYS) break;
            if (layout.waterEdge(root.archX(), root.archZ(), pool) > reach || pool[0] != null) continue;
            BasinLayout.Polyline best = null;
            int at = -1;
            double near = reach;
            for (BasinLayout.Polyline creek : layout.creeks)
                for (int i = PORT_EASE + 2; i < creek.n - PORT_EASE - 2; i++) {
                    double d = Math.hypot(creek.x[i] - root.archX(), creek.z[i] - root.archZ());
                    if (d < near) { near = d; best = creek; at = i; }
                }
            if (best == null) continue;
            BasinLayout.Polyline bay = widen(best, at);
            if (!bayOpen(bay, out)) continue;
            out.add(bay);
        }
        return List.copyOf(out);
    }

    /** A bay keeps clear of the trunk, the town and its paths, the harbour, other bays, falls, ramps and still water. */
    private boolean bayOpen(BasinLayout.Polyline bay, List<BasinLayout.Polyline> others) {
        BasinLayout L = layout;
        BasinLayout.Shape s = new BasinLayout.Shape();
        BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
        for (int k = 0; k < bay.n; k++)
            for (double dx = -PORT_HALF - 5; dx <= PORT_HALF + 5; dx += 2.5) for (double dz = -PORT_HALF - 5; dz <= PORT_HALF + 5; dz += 2.5) {
                double px = bay.x[k] + dx, pz = bay.z[k] + dz;
                if (BasinLayout.edge(bay, px, pz) > 5) continue;
                if (covers(px, pz, 4) || pathDistance(px, pz) < 4 || BasinLayout.edge(harbour, px, pz) < 6) return false;
                if (L.walkDistance(px, pz) < 5) return false;   // a walkway across a bay would be laid on a deck over the water
                for (BasinLayout.Polyline o : others) if (BasinLayout.edge(o, px, pz) < 6) return false;
                if (measure(px - L.viewX, pz - L.viewZ) < 10) return false;
                L.shape(px, pz, s);
                if (s.u < L.band(px, pz, s.hw) + 4) return false;
                if (L.waterfallDistance(px, pz) < 26 || L.onRamp(px, pz, 4) || Math.hypot(px - L.treeX, pz - L.treeZ) < TreeShape.TRUNK_R + 6) return false;
                double f = L.floorY(px, pz);
                if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) return false;
                if (L.waterEdge(px, pz, pool) < 4 && pool[0] != null) return false;
            }
        return true;
    }

    /** Terrain height after levelling: flat on the pad, easing back to y across the blend ring. */
    double level(double px, double pz, double y) {
        if (!covers(px, pz, 0)) return y;
        double m = pad(px, pz);
        if (m <= a) return padY;
        return padY + (y - padY) * Noise.smooth((m - a) / BLEND);
    }

    // ------------------------------------------------------------------ search

    private record Candidate(int chunkX, int chunkZ, Found found, double score) {}
    private record Found(int padY, int relief, boolean riverside) {}

    /**
     * Best site in this basin, or null. A coarse scan with the smallest size ranks candidates. Each size the basin
     * tries (Rules.tried) then goes over every candidate, largest first, before the next smaller one: the best-ranked spots tend to lie by the water,
     * where a bigger pad would cover the creek, so a big town may move to a lower-ranked candidate. The last pass is
     * the smallest size over all candidates, which is the 0.8.x search, so no basin loses its town to the larger sizes.
     */
    static VillageSite search(BasinLayout L) {
        List<Size> sizes = L.rules.tried(L.worldSeed, L.basin);
        double a0 = sizes.get(sizes.size() - 1).a;
        TreeShape t = L.tree();
        List<Candidate> cands = new ArrayList<>();
        BasinLayout.Shape s = new BasinLayout.Shape();
        int cx0 = (int) Math.floor((L.basin.x() - L.extent) / 16), cx1 = (int) Math.floor((L.basin.x() + L.extent) / 16);
        int cz0 = (int) Math.floor((L.basin.z() - L.extent) / 16), cz1 = (int) Math.floor((L.basin.z() + L.extent) / 16);
        for (int cx = cx0; cx <= cx1; cx += 2) for (int cz = cz0; cz <= cz1; cz += 2) {
            double px = cx * 16, pz = cz * 16;
            double dt = Math.hypot(px - L.treeX, pz - L.treeZ);
            if (!roomFor(L, px, pz, dt, a0, s)) continue;
            Found f = check(L, px, pz, 8, a0);
            if (f == null) continue;
            double edge = dt - outer(a0) - TreeShape.TRUNK_R - t.groundReach;
            double score = f.relief * 3 + (f.riverside ? -100 : 0) + Math.min(walkway(L, px, pz), 200) * .2 + Math.abs(edge - 120) * .05;
            cands.add(new Candidate(cx, cz, f, score));
        }
        cands.sort(Comparator.comparingDouble(Candidate::score));
        // Neighbouring candidates ask about the same creek stretches; what does not depend on the site is kept.
        Map<Long, Boolean> ground = new HashMap<>();
        Map<Long, Optional<Dock>> piers = new HashMap<>();
        for (Size size : sizes) {
            int attempts = 0;
            for (Candidate c : cands) {
            double x = c.chunkX * 16, z = c.chunkZ * 16;
            double dt = Math.hypot(x - L.treeX, z - L.treeZ);
            {
                double a = size.a;
                // Larger pads repeat the cheap tests and the coarse check before the fine one.
                if (a != a0 && (!roomFor(L, x, z, dt, a, s) || check(L, x, z, 8, a) == null)) continue;
                // The 0.8.x market pad is sampled every 2 blocks, as it always was. The larger pads have four times the
                // area to cover and every obstacle on them (creeks 13+ blocks wide, ramps and falls with margins of 8 to
                // 40) is wider than 4, so every 4 blocks finds what every 2 would.
                // A bigger pad that has failed this many fine checks does not get the rest of the candidates: the
                // best-ranked spots are the ones tried, and the smallest size still goes over all of them, so no basin
                // loses its town. Counted in tries, not time, so every machine gets the same towns.
                if (size != Size.MARKET && ++attempts > BIG_ATTEMPTS) break;
                Found f = check(L, x, z, size == Size.MARKET ? 2 : 4, a);
                if (f == null) continue;
                BasinLayout.Polyline link = null;
                if (walkway(L, x, z) > a) {
                    link = link(L, x, z, a);
                    if (link == null) continue;
                }
                Port port = port(L, x, z, a, link, ground, piers);
                if (port == null) continue;
                // The widened river may now lie under the link: it must still walk.
                if (link != null && !walkable(L, x, z, a, link.x[link.n - 1], link.z[link.n - 1], Terrain.NONE, port.harbour())) continue;
                BasinLayout.Polyline dockPath = route(x, z, a, port.dock().x() + .5, port.dock().z() + .5);
                return new VillageSite(L, size, c.chunkX, c.chunkZ, f.padY, f.relief, f.riverside, link, port, dockPath);
            }
                    }
        }
        return null;
    }

    /** Farthest pad and blend point from the pad centre: the diagonal. */
    private static double outer(double a) {
        return (a + BLEND) * Math.pow(2, 1 / 3.0);
    }

    /** Cheap tests that a pad of half-size a fits here: clear of the trunk and roots, the rim band and the viewpoint. */
    private static boolean roomFor(BasinLayout L, double px, double pz, double dt, double a, BasinLayout.Shape s) {
        TreeShape t = L.tree();
        double minTree = Math.max(160 + outer(a), TreeShape.TRUNK_R + t.groundReach + 20 + outer(a));
        if (dt < minTree) return false;
        L.shape(px, pz, s);
        if (s.u < L.band(px, pz, s.hw) + a + BLEND) return false;
        return measure(L.viewX - px, L.viewZ - pz) >= a + BLEND + 4;   // keep the viewpoint natural
    }

    /** Where a path to (bx,bz) leaves the pad: the end of the arm street that points most nearly that way. */
    static double[] gate(double x, double z, double a, double bx, double bz) {
        double dx = bx - x, dz = bz - z;
        return Math.abs(dx) >= Math.abs(dz) ? new double[] {x + .5 + Math.copySign(a, dx), z + .5}
            : new double[] {x + .5, z + .5 + Math.copySign(a, dz)};
    }

    double[] gate(double bx, double bz) {
        return gate(x, z, a, bx, bz);
    }

    /** The path from the bell along an arm street to the pad edge, then straight to (bx,bz). */
    private static BasinLayout.Polyline route(double x, double z, double a, double bx, double bz) {
        double[] g = gate(x, z, a, bx, bz);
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
    private static boolean walkable(BasinLayout L, double x, double z, double a, double bx, double bz, int endTop,
                                    BasinLayout.Polyline harbour) {
        double[] g = gate(x, z, a, bx, bz);
        double len = Math.hypot(bx - g[0], bz - g[1]);
        BasinLayout.Shape s = new BasinLayout.Shape();
        BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
        int water = 0;
        for (double d = 0; d <= len; d += 1) {
            double px = g[0] + (bx - g[0]) * d / len, pz = g[1] + (bz - g[1]) * d / len;
            if (measure(px - x, pz - z) <= a + BLEND) continue;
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
                if (measure(ix + .5 - x, iz + .5 - z) <= a + BLEND) last = Terrain.NONE;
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
    private static BasinLayout.Polyline link(BasinLayout L, double x, double z, double a) {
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
            if (walkable(L, x, z, a, t[0], t[1], Terrain.NONE, null)) return route(x, z, a, t[0], t[1]);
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
    private static Port port(BasinLayout L, double x, double z, double a, BasinLayout.Polyline link,
                             Map<Long, Boolean> ground, Map<Long, Optional<Dock>> piers) {
        record Spot(BasinLayout.Polyline creek, int number, int i, double m) {}
        List<Spot> spots = new ArrayList<>();
        for (int number = 0; number < L.creeks.size(); number++) {
            BasinLayout.Polyline creek = L.creeks.get(number);
            for (int i = PORT_EASE + 2; i < creek.n - PORT_EASE - 2; i += 3) {
                double m = measure(creek.x[i] - x, creek.z[i] - z);
                if (m >= a + BLEND + PORT_HALF + 5 && m <= a + BLEND + DOCK_REACH) spots.add(new Spot(creek, number, i, m));
            }
        }
        spots.sort(Comparator.comparingDouble(Spot::m));
        for (Spot spot : spots) {
            BasinLayout.Polyline c = spot.creek;
            int i = spot.i;
            BasinLayout.Polyline harbour = widen(c, i);
            long key = (long) spot.number << 32 | i;
            if (!clearOfPad(L, harbour, x, z, a) || !ground.computeIfAbsent(key, k -> open(L, harbour))) continue;
            // The pier stands on the bank facing the village and points back across the water, along an axis.
            double tx = c.x[i + 2] - c.x[i - 2], tz = c.z[i + 2] - c.z[i - 2], len = Math.hypot(tx, tz);
            if (len == 0) continue;
            double nx = -tz / len, nz = tx / len;
            if (nx * (x - c.x[i]) + nz * (z - c.z[i]) < 0) { nx = -nx; nz = -nz; }
            int ax = Math.abs(nx) >= Math.abs(nz) ? (nx > 0 ? -1 : 1) : 0, az = ax != 0 ? 0 : nz > 0 ? -1 : 1;
            Dock d = piers.computeIfAbsent(key * 9 + (ax + 1) * 3 + az + 1,
                k -> Optional.ofNullable(pier(L, harbour, (int) Math.floor(c.x[i]), (int) Math.floor(c.z[i]), ax, az))).orElse(null);
            if (d != null && walkable(L, x, z, a, d.x() + .5, d.z() + .5, L.waterY + 1, harbour)
                    && clearOfTurning(d, link) && clearOfTurning(d, route(x, z, a, d.x() + .5, d.z() + .5))) return new Port(harbour, d, spot.number, i);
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
    private static boolean clearOfPad(BasinLayout L, BasinLayout.Polyline harbour, double x, double z, double a) {
        for (int k = 0; k < harbour.n; k++)
            for (double dx = -PORT_HALF - 5; dx <= PORT_HALF + 5; dx += 2.5) for (double dz = -PORT_HALF - 5; dz <= PORT_HALF + 5; dz += 2.5) {
                double px = harbour.x[k] + dx, pz = harbour.z[k] + dz;
                if (measure(px - x, pz - z) < a + BLEND + 1 && BasinLayout.edge(harbour, px, pz) <= 5) return false;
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
    private static Found check(BasinLayout L, double x, double z, double step, double a) {
        // Open meadows keep the sightline to the tree: nothing within 40 blocks of a walkway.
        if (L.openMeadow && walkway(L, x, z) < a + BLEND + 40) return null;
        BasinLayout.Shape s = new BasinLayout.Shape();
        double lo = 1e9, hi = -1e9, sum = 0;
        int n = 0;
        double lim = (a + BLEND) * 1.001;
        for (double dx = -lim; dx <= lim; dx += step) for (double dz = -lim; dz <= lim; dz += step) {
            double m = measure(dx, dz);
            if (m > a + BLEND) continue;
            double px = x + dx, pz = z + dz;
            L.shape(px, pz, s);
            if (s.u < L.band(px, pz, s.hw) + 8) return null;
            if (L.waterEdge(px, pz, null) < 4 || L.waterfallDistance(px, pz) < 40 || L.onRamp(px, pz, 8)) return null;
            double f = L.floorY(px, pz);
            if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) return null;
            lo = Math.min(lo, f);
            hi = Math.max(hi, f);
            if (m <= a) {
                sum += f;
                n++;
            }
        }
        if (n == 0 || hi - lo > 8) return null;
        boolean riverside = L.waterEdge(x, z, null) <= lim + 30;
        return new Found((int) Math.round(sum / n), (int) Math.round(hi - lo), riverside);
    }
}
