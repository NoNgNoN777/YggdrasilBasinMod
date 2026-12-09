package forest.yggdrasil;

/**
 * Pure per-column terrain plan. Given the vanilla surface height of a column, it decides the new surface, any water
 * on it, and what kind of ground it is. Worldgen turns the plan into blocks and seals the exposed faces.
 */
final class Terrain {
    static final int NONE = Integer.MIN_VALUE;

    enum Kind { UNTOUCHED, FLOOR, BAND, OUTER, SPINE, WATER, FORD, BERM }

    static final class Column {
        int y;            // top solid block (the bed under water)
        int water = NONE; // top water block, or NONE
        int deck = NONE;  // bridge deck block above a gorge creek, or NONE
        int topY;         // vanilla top block before the edit
        Kind kind = Kind.UNTOUCHED;
        boolean path, pool;
        /** Plan the column as if the village link or dock path crossed it (the site search, before the site exists). */
        boolean asVillagePath;
        /** The widened river a trial village port would add (the site search), or null. */
        BasinLayout.Polyline trialHarbour;

        /** Height of what a player stands on: the deck when there is one, else the top block. */
        int walkTop() {
            return deck != NONE ? deck : y;
        }

        boolean processed() { return kind != Kind.UNTOUCHED; }

        /** The vanilla top block is kept when the surface height did not move. */
        boolean keepsTop() {
            return y == topY && water == NONE && (kind == Kind.FLOOR || kind == Kind.BAND) && !path;
        }
    }

    private Terrain() {}

    /**
     * Under the 0.9.4 rules a boardwalk over still water climbs one block for every two columns from the shore until it
     * stands three blocks above the water, which leaves two free blocks for a boat to pass beneath. (The older rules lay
     * it one block above the water, where it stops every boat.) e is the signed distance to the shore, negative in the
     * water. The deck changes height by at most one block from column to column.
     */
    static int boatRise(BasinLayout layout, double e) {
        if (!layout.rules.riverNetwork()) return 0;
        return Math.max(0, Math.min(2, (int) Math.floor((-e - 1) / 2)));
    }

    /** Y where the waterfall leaves the cliff face; always under the rim, which is at least sea + 4. */
    static int springY(int sea) {
        return sea + 2;
    }

    /** Spring height at a column: the sea waterfall leaves at the sea surface, the others from the cliff face. */
    static int springY(BasinLayout layout, int x, int z, int sea) {
        BasinLayout.Fall f = layout.seaFall;
        if (f != null && Math.hypot(x + .5 - f.x(), z + .5 - f.z()) < f.half() + 8) return sea - 1;
        return springY(sea);
    }

    static void plan(BasinLayout layout, int x, int z, int topY, int sea, Column c) {
        double cx = x + .5, cz = z + .5;
        BasinLayout.Shape s = new BasinLayout.Shape();
        layout.shape(cx, cz, s);
        double u = s.u;
        // Raised ridge: the rim itself sits on the crest, so the cliff below it grows by the same amount.
        int rimY = Math.max(sea + 4, topY + (int) Math.round(layout.bermLift(cx, cz, 0, topY, sea)));
        int floor = layout.floorY(cx, cz);
        double y;
        Kind kind;
        c.water = NONE;
        c.deck = NONE;
        c.path = false;
        c.pool = false;
        c.topY = topY;

        if (u >= 0) {
            double band = layout.band(cx, cz, s.hw);
            if (layout.waterfallDistance(cx, cz) < 16) {
                kind = u < 2 ? Kind.BAND : Kind.FLOOR;
                y = u < 2 ? rimY : floor;
            } else if (u >= band) {
                kind = Kind.FLOOR;
                y = floor;
            } else {
                double t = u / band, rho = layout.rampiness(cx, cz);
                double p = layout.center == BasinLayout.Center.TERRACE ? terrace(layout, cx, cz, t)
                    : cliff(layout, cx, cz, t) * (1 - rho) + .5 * (t + Noise.smooth(t)) * rho;
                kind = Kind.BAND;
                y = rimY + (floor - rimY) * p;
            }
        } else {
            kind = Kind.UNTOUCHED;
            y = topY;
            if (topY < sea + 4) {
                // Low ground and sea around the rim: raise a ridge so the outside water stays outside.
                double raised = sea + 4 + (topY - sea - 4) * Noise.smooth(-u / layout.outerBand);
                if (raised > topY + .5) { y = raised; kind = Kind.OUTER; }
            }
            double lift = layout.bermLift(cx, cz, -u, topY, sea);
            if (topY + lift > y + .5) { y = topY + lift; kind = Kind.BERM; }
            double spine = layout.spineY(cx, cz, sea);
            if (spine != Integer.MIN_VALUE) {
                double lifted = rimY + (spine - rimY) * Noise.smooth(-u / 30);
                if (lifted > y + .5) { y = lifted; kind = Kind.SPINE; }
            }
        }

        if (u >= 0) {
            double fan = layout.fan(cx, cz, rimY, floor), lift = 0;
            if (fan > y + .5) { lift = fan - y; y = fan; kind = Kind.BAND; }
            double dt = Math.hypot(cx - layout.treeX, cz - layout.treeZ), flat = TreeShape.TRUNK_R + 45;
            if (kind == Kind.FLOOR && dt < flat + 40)
                y = layout.treeBaseY + (y - layout.treeBaseY) * Noise.smooth((dt - flat) / 40);
            VillageSite village = layout.village();
            if (village != null && kind == Kind.FLOOR) y = village.level(cx, cz, y);

            double wall = layout.ringWall(cx, cz, floor);
            if (wall > y + .5) { y = wall; kind = Kind.BAND; }
            double dry = y;

            BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
            double e = layout.waterEdge(cx, cz, pool);
            // A village port opens the creek out into a wider, deeper stretch at the same water level.
            // Turning bays for old landings (0.9.4) open the creek the same way.
            double port = village != null ? village.portEdge(cx, cz)
                : c.trialHarbour == null ? Double.POSITIVE_INFINITY : BasinLayout.edge(c.trialHarbour, cx, cz);
            if (port < e) e = port;
            // Only the face the water falls from stays dry; the cliff feet beside it can hold the pool and creek.
            boolean fallFace = kind == Kind.BAND && u < 2 && layout.waterfallDistance(cx, cz) < 22;
            // Where a creek crosses a fan it cuts a shallow valley through it rather than a slot.
            double bank = 5 + Math.min(40, lift * 1.2);
            if (!fallFace && e < bank) {
                if (e >= 0) {
                    y = layout.waterY + (y - layout.waterY) * Noise.smooth(e / bank);
                } else {
                    int depth = pool[0] != null ? 1 + (int) Math.round(Math.min(pool[0].depth() - 1, -e / 2.5)) : 1;
                    if (port < 0) depth = Math.max(depth, 1 + (int) Math.round(Math.min(2, -port / 2)));
                    y = layout.waterY - depth;
                    c.water = layout.waterY;
                    c.pool = pool[0] != null || port < 0;
                    kind = Kind.WATER;
                }
            }
            if (layout.walkDistance(cx, cz) < 1.7) {
                // A walkway that runs under a giant fall's curtain crosses its plunge pools as a boardwalk too.
                boolean still = pool[0] == BasinLayout.LAKE || pool[0] == BasinLayout.SINK || pool[0] != null && layout.seaPools.contains(pool[0])
                    || port < 0;   // a walkway that waded the creek crosses the deeper port on a boardwalk
                if (layout.center == BasinLayout.Center.GORGE && dry - y > 3) {
                    c.deck = (int) Math.round(dry);   // plank bridge across the gorge at meadow height
                } else if (kind == Kind.WATER && still) {
                    // Flowing creeks stay waded under every rule set. A creek is too narrow for the deck to rise, so a
                    // deck there would sit one block above the water and close the boat route to old landings.
                    c.deck = layout.waterY + 1 + boatRise(layout, e);   // boardwalk above the lake, water keeps flowing underneath
                } else if (kind == Kind.WATER && !c.pool) {
                    // Creeks are one block deep and waded; no stones, so nothing ever cuts the water off.
                } else if (kind == Kind.FLOOR || kind == Kind.BAND) c.path = true;
            }
            // The village's link and dock path: dirt on dry ground. Where the ground dips more than a block below the
            // floor (creek banks, gorges) a plank bridge carries on at floor height, so the walk never steps more than
            // one block; a shallow creek gets a deck one block above the water.
            if (c.asVillagePath || village != null && village.onPath(cx, cz)) {
                if (c.deck != NONE) {
                    // the walkway's own bridge or boardwalk
                } else if (dry - y > 1) c.deck = (int) Math.round(dry);
                else if (kind == Kind.WATER) c.deck = layout.waterY + 1;
                else if (kind == Kind.FLOOR || kind == Kind.BAND) c.path = true;
            }
        }
        // Sea channel through the rim: sea-level water over a bed four blocks down, out to open water.
        if (u < 2 && layout.seaChannel(cx, cz) < layout.seaHalf()) {
            y = Math.min(y, Math.min(topY, sea - 4));
            c.water = sea - 1;
            c.pool = true;
            c.deck = NONE;
            c.path = false;
            kind = Kind.WATER;
        }
        // Rocks on the lip of a giant sea fall stand a little above the sea and part the curtain.
        if (u < 2 && layout.seaRock(cx, cz)) {
            y = sea + (Noise.hash(layout.seed + 218, x, z) & 1);
            c.water = NONE;
            c.deck = NONE;
            c.path = c.pool = false;
            kind = Kind.BAND;
        }
        c.y = (int) Math.round(y);
        c.kind = kind;
    }

    /** Amphitheatre: wide flat steps with short vertical risers, 0 at the rim, 1 at the floor. */
    private static double terrace(BasinLayout layout, double x, double z, double t) {
        int n = 6 + layout.terraces;
        double q = Noise.clamp(t * n + .25 * Noise.fbm(layout.seed + 43, x, z, 80, 1), 0, n);
        int i = (int) Math.min(n - 1, Math.floor(q));
        double f = q - i;
        return Noise.clamp((i + Noise.smooth((f - .82) / .18)) / n, 0, 1);
    }

    /** Stepped cliff profile: 0 at the rim, 1 at the floor, flat ledges between near-vertical drops. */
    private static double cliff(BasinLayout layout, double x, double z, double t) {
        int n = layout.terraces;
        double q = Noise.clamp(t * n + .3 * Noise.fbm(layout.seed + 41, x, z, 40, 1), 0, n);
        int i = (int) Math.min(n - 1, Math.floor(q));
        double f = q - i;
        return Noise.clamp((i + Noise.smooth((f - .45) / .55)) / n, 0, 1);
    }

    /** 1 = spring in a cliff face, 2 = falling sheet in front of it, 0 = neither. Checks every waterfall. */
    static int waterfall(BasinLayout layout, int x, int z) {
        for (BasinLayout.Fall f : layout.falls) {
            if (Math.abs(x - f.x()) > f.half() + 5 || Math.abs(z - f.z()) > f.half() + 5) continue;
            if (source(layout, f, x, z)) return 1;
            double fx = f.x() + f.nx() * 1.4, fz = f.z() + f.nz() * 1.4;
            // A giant fall's curtain reaches one column past its source disc, so its two ends pour too.
            double reach = f.half() + (f.sea() && f.half() >= 20 ? 1.5 : .6);
            if (Math.hypot(x + .5 - fx, z + .5 - fz) > reach || layout.inside(x + .5, z + .5) < 2) continue;
            if (source(layout, f, x + 1, z) || source(layout, f, x - 1, z) || source(layout, f, x, z + 1) || source(layout, f, x, z - 1)) return 2;
        }
        return 0;
    }

    private static boolean source(BasinLayout layout, BasinLayout.Fall f, int x, int z) {
        double fx = f.x() + f.nx() * 1.4, fz = f.z() + f.nz() * 1.4;
        if (Math.hypot(x + .5 - fx, z + .5 - fz) > f.half() || f.sea() && layout.seaRock(x + .5, z + .5)) return false;
        double u = layout.inside(x + .5, z + .5);
        if (u < .4 || u >= 2) return false;
        return layout.inside(x + 1.5, z + .5) >= 2 || layout.inside(x - .5, z + .5) >= 2
            || layout.inside(x + .5, z + 1.5) >= 2 || layout.inside(x + .5, z - .5) >= 2;
    }
}
