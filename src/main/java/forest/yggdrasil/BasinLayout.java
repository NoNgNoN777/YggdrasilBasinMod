package forest.yggdrasil;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The seed-chosen plan of one basin, in world coordinates. Every chunk, the biome fill, the structure filter and the
 * locate command read the same plan, so neighbouring chunks always agree. No Minecraft classes are used here.
 */
public final class BasinLayout {
    public enum Archetype { FORKED_MEADOW, CLIFF_RIBBON, TWIN_CLEARING, COASTAL_CRESCENT }
    enum CliffStyle { STONE, TERRACOTTA }

    /** Blocks from the centre that any edit may reach; the centre sits at least 800 blocks inside its grid cell. */
    static final double MAX_EXTENT = 760;
    /** Creek, small trees and pools keep this far from the giant trunk axis. */
    static final double TRUNK_CLEAR = TreeShape.TRUNK_R + 30;

    record P(double x, double z) {
        P add(P o) { return new P(x + o.x, z + o.z); }
        P sub(P o) { return new P(x - o.x, z - o.z); }
        P mul(double k) { return new P(x * k, z * k); }
        double len() { return Math.hypot(x, z); }
        double dist(P o) { return Math.hypot(x - o.x, z - o.z); }
        P unit() { double l = len(); return l < 1e-9 ? new P(1, 0) : new P(x / l, z / l); }
        P left() { return new P(-z, x); }
        P lerp(P o, double t) { return new P(x + (o.x - x) * t, z + (o.z - z) * t); }
        P rot(double a) { double c = Math.cos(a), s = Math.sin(a); return new P(x * c - z * s, x * s + z * c); }
        double angle() { return Math.atan2(z, x); }
        static P dir(double a) { return new P(Math.cos(a), Math.sin(a)); }
    }

    record Cap(double ax, double az, double dx, double dz, double len2, double ra, double rb) {}

    /** A walkable fan: full height at the rim end (a), floor height at the inner end (b). It only ever adds ground. */
    record Ramp(double ax, double az, double dx, double dz, double len2, double halfWidth, double side) {}

    record Pool(double x, double z, double r, int depth) {
        P center() { return new P(x, z); }
    }

    /** Shape sample: inside distance in blocks (positive inside) and the half-width of the nearest arm. */
    static final class Shape { double u, hw; }

    private record Key(long seed, int gx, int gz) {}
    private static final Map<Key, BasinLayout> CACHE = new ConcurrentHashMap<>();

    public static BasinLayout of(long seed, Basin basin) {
        Key key = new Key(seed, basin.gridX(), basin.gridZ());
        BasinLayout layout = CACHE.get(key);
        if (layout != null) return layout;
        if (CACHE.size() > 96) CACHE.clear();
        return CACHE.computeIfAbsent(key, k -> new BasinLayout(seed, basin));
    }

    public final Basin basin;
    public final Archetype type;
    final long seed;
    final CliffStyle style;
    private final double cos, sin;
    private final int mirror;

    final List<Cap> caps = new ArrayList<>();
    double blend;
    double edgeAmp, warpAmp, rampWave, rampBias;
    public final int waterY;
    final double cliffW, slopeW, outerBand;
    final int terraces;
    final List<Ramp> ramps = new ArrayList<>();
    final List<Pool> pools = new ArrayList<>();
    double wfX, wfZ, wfNX, wfNZ;
    Polyline creek;
    final List<Polyline> walkways = new ArrayList<>();
    final List<Double> approaches = new ArrayList<>();
    public double treeX, treeZ;
    public final int treeBaseY;
    final double treeAngle;
    public double viewX, viewZ;
    public int viewY;
    public float viewYaw, viewPitch;
    boolean spine;
    double spineX, spineZ, spineR;
    String[] palette;
    double[] paletteWeight;
    double extent;
    /** Scale of the archetype sketch; starts at 1.22 so the wider tree still has open meadow around it. */
    private double size;
    private volatile TreeShape tree;

    private BasinLayout(long worldSeed, Basin basin) {
        this.basin = basin;
        this.seed = Noise.mix(worldSeed ^ 0x5947474452L);
        Random r = new Random(Noise.hash(worldSeed ^ 0x4C41594FL, basin.gridX(), basin.gridZ()));
        type = Archetype.values()[(int) (Noise.unit(Noise.hash(worldSeed ^ 0x54595045L, basin.gridX(), basin.gridZ())) * 4)];
        double theta = r.nextDouble() * Math.PI * 2;
        cos = Math.cos(theta);
        sin = Math.sin(theta);
        mirror = r.nextBoolean() ? 1 : -1;
        waterY = 4 + r.nextInt(3);
        treeBaseY = waterY + 2;
        cliffW = 6 + r.nextInt(6);
        slopeW = 46 + r.nextInt(26);
        outerBand = 28 + r.nextInt(13);
        terraces = 2 + r.nextInt(3);
        double baseEdge = rr(r, 10, 20), baseWave = rr(r, 95, 140);
        warpAmp = rr(r, 18, 32);
        treeAngle = r.nextDouble() * Math.PI * 2;
        style = type == Archetype.CLIFF_RIBBON ? CliffStyle.TERRACOTTA : CliffStyle.STONE;
        long shapeSeed = r.nextLong();
        // Shrink the sketch until every edit fits well inside the grid cell.
        for (size = 1.22; ; size *= .93) {
            caps.clear(); ramps.clear(); pools.clear(); walkways.clear(); approaches.clear();
            creek = null;
            spine = false;
            edgeAmp = baseEdge;
            rampWave = baseWave;
            rampBias = .12;
            Random shape = new Random(shapeSeed);
            switch (type) {
                case FORKED_MEADOW -> forked(shape);
                case CLIFF_RIBBON -> ribbon(shape);
                case TWIN_CLEARING -> twin(shape);
                case COASTAL_CRESCENT -> crescent(shape);
            }
            extent = measureExtent();
            boolean treeFits = Math.hypot(treeX - basin.x(), treeZ - basin.z()) + 250 <= MAX_EXTENT + 30;
            if (extent <= MAX_EXTENT - 20 && treeFits || size < .8) break;
        }
        chooseView();
    }

    // ---------------------------------------------------------------- queries

    /** Inside distance in blocks: positive inside the outline, negative outside. */
    double inside(double x, double z) {
        Shape s = new Shape();
        shape(x, z, s);
        return s.u;
    }

    void shape(double x, double z, Shape out) {
        double wx = x + warpAmp * Noise.fbm(seed + 11, x, z, 260, 2);
        double wz = z + warpAmp * Noise.fbm(seed + 12, x, z, 260, 2);
        double d = Double.POSITIVE_INFINITY, best = Double.POSITIVE_INFINITY, hw = 0;
        for (Cap c : caps) {
            double px = wx - c.ax, pz = wz - c.az;
            double t = c.len2 == 0 ? 0 : Noise.clamp((px * c.dx + pz * c.dz) / c.len2, 0, 1);
            double r = c.ra + (c.rb - c.ra) * t;
            double di = Math.hypot(px - t * c.dx, pz - t * c.dz) - r;
            if (di < best) { best = di; hw = r; }
            if (d == Double.POSITIVE_INFINITY) d = di;
            else {
                double h = Math.max(blend - Math.abs(d - di), 0) / blend;
                d = Math.min(d, di) - h * h * blend * .25;
            }
        }
        double amp = edgeAmp * Noise.clamp((hw - 18) / 70, .25, 1);
        out.u = -d + amp * Noise.fbm(seed + 13, x, z, 140, 3);
        out.hw = hw;
    }

    /** 0 = sheer cliff, 1 = grassy slope. The waterfall always falls down a sheer face. */
    double rampiness(double x, double z) {
        double n = Noise.fbm(seed + 21, x, z, rampWave, 2);
        double r = Noise.smooth((n - rampBias) / .22 + .5);
        return r * Noise.smooth((waterfallDistance(x, z) - 18) / 18);
    }

    /** Width of the cliff or slope band measured inward from the outline. */
    double band(double x, double z, double hw) {
        if (waterfallDistance(x, z) < 16) return 2;
        double slope = Math.max(cliffW, Math.min(slopeW, .55 * hw));
        return cliffW + (slope - cliffW) * rampiness(x, z);
    }

    int floorY(double x, double z) {
        double n = Noise.fbm(seed + 31, x, z, 95, 2);
        return waterY + (int) Math.round(Noise.clamp(1.4 + 2.8 * n, 0, 4));
    }

    double waterfallDistance(double x, double z) {
        return Math.hypot(x - wfX, z - wfZ);
    }

    /** Distance to the edge of open water (creek or pool); negative inside. pool[0] is set when a pool is closest. */
    double waterEdge(double x, double z, Pool[] pool) {
        double[] w = new double[1];
        double e = creek == null ? Double.POSITIVE_INFINITY : creek.distance(x, z, w) - w[0];
        if (pool != null) pool[0] = null;
        for (Pool p : pools) {
            double ep = Math.hypot(x - p.x, z - p.z) - p.r;
            if (ep < e) { e = ep; if (pool != null) pool[0] = p; }
        }
        return e;
    }

    double walkDistance(double x, double z) {
        double best = Double.POSITIVE_INFINITY;
        for (Polyline w : walkways) best = Math.min(best, w.distance(x, z, null));
        return best;
    }

    /** Spine (rock ridge) height for the coastal crescent, or Integer.MIN_VALUE where there is none. */
    double spineY(double x, double z, int sea) {
        if (!spine) return Integer.MIN_VALUE;
        double s = Noise.smooth((spineR - Math.hypot(x - spineX, z - spineZ)) / 90);
        if (s <= 0) return Integer.MIN_VALUE;
        return sea + 10 + 36 * s + 9 * Noise.fbm(seed + 51, x, z, 70, 2);
    }

    boolean nearSpine(double x, double z, double margin) {
        return spine && Math.hypot(x - spineX, z - spineZ) < spineR + margin;
    }

    /** True when a column at (x,z) may be edited: inside the outline, the outer ridge band or the crescent spine. */
    boolean inZone(double x, double z, double margin) {
        if (Math.hypot(x - basin.x(), z - basin.z()) > extent + margin) return false;
        return inside(x, z) >= -(outerBand + margin) || nearSpine(x, z, margin);
    }

    /** Columns that should carry the basin biome. */
    boolean inBiome(double x, double z) {
        if (Math.hypot(x - basin.x(), z - basin.z()) > extent) return false;
        return inside(x, z) >= -6 || nearSpine(x, z, 0);
    }

    boolean touchesChunk(int x0, int z0) {
        return inZone(x0 + 8, z0 + 8, 34);
    }

    /** Whether a box on the XZ plane comes within margin blocks of the edited zone. */
    public boolean touches(int minX, int minZ, int maxX, int maxZ, int margin) {
        double nx = Noise.clamp(basin.x(), minX, maxX), nz = Noise.clamp(basin.z(), minZ, maxZ);
        if (Math.hypot(nx - basin.x(), nz - basin.z()) > extent + margin) return false;
        int step = 6;
        for (int x = minX; ; x = Math.min(maxX, x + step)) {
            for (int z = minZ; ; z = Math.min(maxZ, z + step)) {
                if (inZone(x, z, margin + step)) return true;
                if (z == maxZ) break;
            }
            if (x == maxX) break;
        }
        return false;
    }

    TreeShape tree() {
        TreeShape t = tree;
        if (t == null) synchronized (this) {
            if ((t = tree) == null) tree = t = new TreeShape(this);
        }
        return t;
    }

    // ---------------------------------------------------------------- read-only view for QA tools

    public boolean inZone(double x, double z) {
        return inZone(x, z, 0);
    }

    /** Water the layout places on purpose: creek, pools and the waterfall. Anything else in the zone is a leak. */
    public boolean expectsWater(int x, int y, int z, int sea) {
        int fall = Terrain.waterfall(this, x, z), spring = Terrain.springY(sea);
        if (fall == 1 && y == spring || fall == 2 && y <= spring) return true;
        return y <= waterY && y >= waterY - 4 && waterEdge(x + .5, z + .5, null) < .5;
    }

    /** Evenly spaced creek centre points as {x, z}. */
    public List<double[]> creekSamples(int count) {
        List<double[]> out = new ArrayList<>();
        if (creek == null) return out;
        for (int i = 0; i < count; i++) {
            int k = (int) Math.round((double) i * (creek.n - 1) / Math.max(1, count - 1));
            out.add(new double[] {creek.x[k], creek.z[k]});
        }
        return out;
    }

    /** Edge point of the waterfall and the inward normal, {x, z, nx, nz}. */
    public double[] waterfallPoint() {
        return new double[] {wfX, wfZ, wfNX, wfNZ};
    }

    /** Point on the outline reached by walking from the tree in the given direction, {x, z}. */
    public double[] edgeFromTree(double angle) {
        P p = edge(tree2(), P.dir(angle));
        return new double[] {p.x, p.z};
    }

    /** Walkway points between the given distances from the trunk axis, {x, z}. */
    public List<double[]> walkSamples(double near, double far) {
        List<double[]> out = new ArrayList<>();
        for (Polyline w : walkways) for (int i = 0; i < w.n; i++) {
            double d = Math.hypot(w.x[i] - treeX, w.z[i] - treeZ);
            if (d >= near && d <= far) out.add(new double[] {w.x[i], w.z[i]});
        }
        return out;
    }

    public boolean onFloor(double x, double z) {
        Shape s = new Shape();
        shape(x, z, s);
        return s.u >= band(x, z, s.hw) + 4 && waterEdge(x, z, null) > 4 && walkDistance(x, z) > 3 && fan(x, z, 140, floorY(x, z)) < floorY(x, z);
    }

    public static double trunkRadius() {
        return TreeShape.TRUNK_R;
    }

    public String typeName() {
        return switch (type) {
            case FORKED_MEADOW -> "forked meadow";
            case CLIFF_RIBBON -> "red cliff ribbon";
            case TWIN_CLEARING -> "twin clearings";
            case COASTAL_CRESCENT -> "coastal crescent";
        };
    }

    // ---------------------------------------------------------------- archetypes (local frame)

    private void forked(Random r) {
        P j = new P(rr(r, -30, 30), rr(r, -30, 30));
        double hub = rr(r, 165, 195);
        circle(j, hub);
        P[] tip = new P[3], dir = new P[3], mid = new P[3];
        double[] phi = new double[3], wMid = new double[3];
        double start = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 3; i++) {
            phi[i] = start + i * Math.PI * 2 / 3 + rr(r, -.28, .28);
            double bend = rr(r, -.32, .32), len = rr(r, 380, 445), w0 = rr(r, 105, 130), w1 = rr(r, 62, 88);
            mid[i] = j.add(P.dir(phi[i]).mul(len * .5));
            dir[i] = P.dir(phi[i] + bend);
            tip[i] = mid[i].add(dir[i].mul(len * .5));
            wMid[i] = (w0 + w1) / 2;
            cap(j, mid[i], w0, wMid[i]);
            cap(mid[i], tip[i], wMid[i], w1);
        }
        blend = 55;
        setTree(world(j));
        waterfall(tip[0], dir[0]);
        P entrance = ramp(tip[1], dir[1], rr(r, 150, 185), rr(r, 30, 40));
        if (r.nextBoolean()) ramp(tip[2], dir[2], rr(r, 120, 150), rr(r, 26, 34));
        int side = r.nextBoolean() ? 1 : -1;
        P lat = dir[0].left().mul(side);
        creek(List.of(pools.get(0).center(),
                world(tip[0].lerp(mid[0], .45).add(lat.mul(wMid[0] * .35))),
                world(mid[0].add(lat.mul(wMid[0] * .3))),
                world(j.add(P.dir(phi[0] + side * .35).mul(hub * 1.05)))),
            r, rr(r, 11, 15));
        walkway(List.of(entrance, world(tip[1].sub(dir[1].mul(150))), world(mid[1].add(dir[1].left().mul(-side * 25)))), r);
        palette = new String[] {"birch", "super_birch_bees_0002", "oak", "fancy_oak"};
        paletteWeight = new double[] {.28, .14, .32, .26};
    }

    private void ribbon(Random r) {
        P p0 = new P(-430, rr(r, -50, 50)), p1 = new P(-220, rr(r, -35, 35)), k = new P(rr(r, -30, 30), rr(r, -25, 25));
        P dirA = k.sub(p1).unit();
        int turn = r.nextBoolean() ? 1 : -1;
        P dirB = dirA.rot(turn * rr(r, .75, 1.1));
        P p3 = k.add(dirB.mul(rr(r, 200, 235)));
        P dirC = dirB.rot(-turn * rr(r, .15, .45));
        P p4 = p3.add(dirC.mul(rr(r, 185, 220)));
        // centre the composition on the basin point
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (P p : new P[] {p0, p1, k, p3, p4}) {
            minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
            minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z);
        }
        P shift = new P(-(minX + maxX) / 2, -(minZ + maxZ) / 2);
        p0 = p0.add(shift); p1 = p1.add(shift); k = k.add(shift); p3 = p3.add(shift); p4 = p4.add(shift);
        double wEnd = rr(r, 58, 72), wMid = rr(r, 82, 100), knee = rr(r, 150, 175);
        cap(p0, p1, wEnd, wMid);
        cap(p1, k, wMid, wMid);
        cap(k, p3, wMid, wMid);
        cap(p3, p4, wMid, wEnd);
        P outer = dirA.sub(dirB).unit();
        P kc = k.add(outer.mul(rr(r, 25, 45)));
        circle(kc, knee);
        blend = 40;
        rampBias = .2;
        rampWave = rr(r, 65, 85);
        setTree(world(kc.add(outer.mul(rr(r, 0, 20)))));
        int side = r.nextBoolean() ? 1 : -1;
        P latC = dirC.left().mul(side), latA = dirA.left().mul(side);
        waterfall(p3.lerp(p4, .55).add(latC.mul(wMid * .3)), latC);
        P entrance = ramp(p0, p0.sub(p1).unit(), rr(r, 150, 185), rr(r, 28, 36));
        if (r.nextBoolean()) ramp(p4, dirC, rr(r, 130, 160), rr(r, 26, 32));
        creek(List.of(pools.get(0).center(),
                world(p3.lerp(p4, .25).add(latC.mul(wMid * .5))),
                world(k.add(dirB.mul(60)).add(dirB.left().mul(side * wMid * .5))),
                world(p1.lerp(k, .55).add(latA.mul(wMid * .5))),
                world(p1.lerp(k, .2).add(latA.mul(wMid * .3)))),
            r, rr(r, 10, 14));
        walkway(List.of(entrance, world(p0.lerp(p1, .7)), world(p1.lerp(k, .5).sub(latA.mul(wMid * .25)))), r);
        palette = new String[] {"oak", "acacia", "fancy_oak"};
        paletteWeight = new double[] {.35, .35, .3};
    }

    private void twin(Random r) {
        double big = rr(r, 215, 250), small = rr(r, 118, 145), neck = rr(r, 80, 125), nw = rr(r, 24, 34);
        double x1 = 0, x2 = big + neck + small, z2 = rr(r, -55, 55);
        double mid = ((x1 - big) + (x2 + small)) / 2;
        P c1 = new P(x1 - mid, 0), c2 = new P(x2 - mid, z2);
        circle(c1, big);
        circle(c2, small);
        P n0 = c1.add(c2.sub(c1).unit().mul(big * .75)), n1 = c2.add(c1.sub(c2).unit().mul(small * .7));
        cap(n0, n1, nw, nw * .9);
        blend = 16;
        edgeAmp *= .8;
        rampBias = .2;
        P toSmall = c2.sub(c1).unit();
        setTree(world(c1.add(toSmall.mul(-rr(r, 10, 40))).add(toSmall.left().mul(rr(r, -35, 35)))));
        P fall = toSmall.rot(rr(r, -.6, .6));
        waterfall(c2, fall);
        P entranceDir = toSmall.mul(-1).rot(rr(r, -.8, .8));
        P entrance = ramp(c1, entranceDir, rr(r, 150, 180), rr(r, 30, 40));
        int side = r.nextBoolean() ? 1 : -1;
        P lat = fall.left().mul(side);
        List<P> ctl = new ArrayList<>();
        ctl.add(pools.get(0).center());
        ctl.add(world(c2.add(fall.mul(small * .35)).add(lat.mul(small * .45))));
        if (r.nextBoolean()) {
            ctl.add(world(c2.add(lat.mul(small * .3)).sub(fall.mul(small * .25))));
            ctl.add(world(c2.lerp(n1, .55).add(lat.mul(small * .2))));
        } else {
            ctl.add(world(c2.lerp(n1, .7)));
            ctl.add(world(n0.lerp(n1, .5)));
            ctl.add(world(c1.add(toSmall.rot(side * .65).mul(big * .7))));
        }
        creek(ctl, r, rr(r, 10, 14));
        walkway(List.of(entrance, world(c1.add(entranceDir.mul(big - 150)))), r);
        walkwayFromTree(List.of(world(n0), world(n1), world(c2.add(fall.mul(small * .2)))), r);
        palette = new String[] {"birch", "super_birch_bees_0002", "spruce", "oak"};
        paletteWeight = new double[] {.33, .2, .27, .2};
    }

    private void crescent(Random r) {
        double ra = rr(r, 285, 320), span = rr(r, 3.7, 4.3), wWide = rr(r, 145, 170), wNarrow = rr(r, 58, 72);
        double a0 = -span / 2;
        int n = 8;
        P[] pts = new P[n + 1];
        double[] w = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double f = (double) i / n;
            pts[i] = P.dir(a0 + span * f).mul(ra);
            w[i] = wWide + (wNarrow - wWide) * Math.pow(f, .8);
        }
        for (int i = 0; i < n; i++) cap(pts[i], pts[i + 1], w[i], w[i + 1]);
        circle(pts[0], wWide * 1.02);
        blend = 40;
        spine = true;
        P s = world(P.dir(Math.PI).mul(40));
        spineX = s.x; spineZ = s.z; spineR = (ra - 40) * size;
        setTree(world(P.dir(a0 + span * .1).mul(ra + wWide * .08)));
        P tipDir = P.dir(a0 + span + Math.PI / 2);
        waterfall(pts[n], tipDir);
        P capDir = P.dir(a0 - Math.PI / 2);
        P entrance = ramp(pts[0], capDir, rr(r, 140, 170), rr(r, 32, 42));
        List<P> ctl = new ArrayList<>();
        ctl.add(pools.get(0).center());
        for (int i = n - 1; i >= 3; i--) {
            double a = a0 + span * i / n;
            ctl.add(world(P.dir(a).mul(ra + w[i] * .5)));
        }
        creek(ctl, r, rr(r, 12, 16));
        walkway(List.of(entrance, world(pts[0].add(capDir.mul(-wWide * .2)))), r);
        palette = new String[] {"oak", "fancy_oak", "birch"};
        paletteWeight = new double[] {.4, .35, .25};
    }

    // ---------------------------------------------------------------- builders

    /** Local layout frame to world: scale, mirror, rotate, move to the basin point. */
    private P world(P l) {
        double x = l.x * size, z = l.z * size * mirror;
        return new P(basin.x() + x * cos - z * sin, basin.z() + x * sin + z * cos);
    }

    private P worldVec(P v) {
        return new P(v.x * cos - mirror * v.z * sin, v.x * sin + mirror * v.z * cos).unit();
    }

    private void cap(P a, P b, double ra, double rb) {
        P wa = world(a), wb = world(b);
        double dx = wb.x - wa.x, dz = wb.z - wa.z;
        caps.add(new Cap(wa.x, wa.z, dx, dz, dx * dx + dz * dz, ra * size, rb * size));
    }

    private void circle(P c, double r) {
        cap(c, c, r, r);
    }

    private void setTree(P p) {
        treeX = p.x;
        treeZ = p.z;
    }

    private P tree2() {
        return new P(treeX, treeZ);
    }

    /** Walks from an interior point along dir until the outline. */
    private P edge(P from, P dir) {
        double step = 2;
        P p = from;
        if (inside(p.x, p.z) <= 0) return p;
        for (int i = 0; i < 600 && inside(p.x, p.z) > 0; i++) p = p.add(dir.mul(step));
        P lo = p.sub(dir.mul(step)), hi = p;
        for (int i = 0; i < 10; i++) {
            P m = lo.lerp(hi, .5);
            if (inside(m.x, m.z) > 0) lo = m; else hi = m;
        }
        return lo;
    }

    /** Unit vector pointing into the basin (up the inside-distance gradient). */
    private P inward(P p) {
        double e = 2;
        return new P(inside(p.x + e, p.z) - inside(p.x - e, p.z), inside(p.x, p.z + e) - inside(p.x, p.z - e)).unit();
    }

    private void waterfall(P localFrom, P localDir) {
        P dir = worldVec(localDir);
        P w = edge(world(localFrom), dir);
        P n = inward(w.sub(dir.mul(4)));
        wfX = w.x; wfZ = w.z; wfNX = n.x; wfNZ = n.z;
        pools.add(new Pool(w.x + n.x * 8, w.z + n.z * 8, 8, 3));
    }

    private P ramp(P localFrom, P localDir, double inner, double halfWidth) {
        P dir = worldVec(localDir);
        P e = edge(world(localFrom), dir);
        P a = e.add(dir.mul(2)), b = e.sub(dir.mul(inner));
        double dx = b.x - a.x, dz = b.z - a.z;
        ramps.add(new Ramp(a.x, a.z, dx, dz, dx * dx + dz * dz, halfWidth, .95));
        return e.sub(dir.mul(3));
    }

    private void creek(List<P> control, Random r, double pondR) {
        List<P> pts = spline(control, 4);
        meander(pts, rr(r, 5, 11), rr(r, 70, 110), r.nextDouble() * 6.283);
        P plunge = control.get(0);
        P tree = tree2();
        for (int iter = 0; iter < 48; iter++) {
            for (int i = 1; i < pts.size() - 1; i++) {
                P p = pts.get(i);
                if (p.dist(plunge) > 22) {
                    Shape s = new Shape();
                    shape(p.x, p.z, s);
                    double need = band(p.x, p.z, s.hw) + 3.4 + 5 + 4;
                    if (s.u < need) p = p.add(inward(p).mul(Math.min(6, (need - s.u) * .6)));
                }
                double dt = p.dist(tree);
                if (dt < TRUNK_CLEAR) p = p.add(p.sub(tree).unit().mul(Math.min(6, (TRUNK_CLEAR - dt) * .6)));
                for (Ramp rp : ramps) {
                    double t = ((p.x - rp.ax) * rp.dx + (p.z - rp.az) * rp.dz) / rp.len2;
                    if (t < -.05 || t > 1) continue;
                    double len = Math.sqrt(rp.len2);
                    double cx = rp.ax + rp.dx * t, cz = rp.az + rp.dz * t;
                    if (Math.hypot(p.x - cx, p.z - cz) > rp.halfWidth + 16) continue;
                    p = p.add(new P(rp.dx, rp.dz).unit().mul(Math.min(6, ((1 - t) * len + 6) * .5)));
                }
                pts.set(i, p);
            }
            List<P> smooth = new ArrayList<>(pts);
            for (int i = 1; i < pts.size() - 1; i++)
                smooth.set(i, pts.get(i).mul(.5).add(pts.get(i - 1).add(pts.get(i + 1)).mul(.25)));
            pts = smooth;
        }
        pts = resample(pts, 3);
        double[] widths = new double[pts.size()];
        double total = 3 * (pts.size() - 1);
        for (int i = 0; i < widths.length; i++) {
            double s = 3 * i;
            widths[i] = 2.1 + .5 * (1 + Noise.fbm(seed + 61, s, 0, 60, 2)) + .5 * Noise.smooth((s - total + 25) / 25);
        }
        creek = new Polyline(pts, widths, 24);
        P end = pts.get(pts.size() - 1);
        pools.add(new Pool(end.x, end.z, pondR, 2));
    }

    private void walkway(List<P> control, Random r) {
        List<P> ctl = new ArrayList<>(control);
        P last = ctl.get(ctl.size() - 1), tree = tree2();
        P approach = last.sub(tree).unit();
        ctl.add(tree.add(approach.mul(TreeShape.TRUNK_R + 2)));
        addWalk(ctl, r, approach);
    }

    private void walkwayFromTree(List<P> control, Random r) {
        P tree = tree2(), approach = control.get(0).sub(tree).unit();
        List<P> ctl = new ArrayList<>();
        ctl.add(tree.add(approach.mul(TreeShape.TRUNK_R + 2)));
        ctl.addAll(control);
        addWalk(ctl, r, approach);
    }

    private void addWalk(List<P> ctl, Random r, P approach) {
        List<P> pts = spline(ctl, 3);
        meander(pts, rr(r, 2, 4), rr(r, 35, 55), r.nextDouble() * 6.283);
        pts = resample(pts, 2);
        double[] w = new double[pts.size()];
        Arrays.fill(w, 1.7);
        walkways.add(new Polyline(pts, w, 16));
        approaches.add(approach.angle());
    }

    private void chooseView() {
        P tree = tree2(), best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        List<P> candidates = new ArrayList<>();
        for (Polyline w : walkways) for (int i = 0; i < w.n; i += 3) candidates.add(new P(w.x[i], w.z[i]));
        for (int rad = 200; rad <= 340; rad += 20)
            for (int a = 0; a < 360; a += 6) candidates.add(tree.add(P.dir(Math.toRadians(a)).mul(rad)));
        for (P c : candidates) {
            Shape s = new Shape();
            shape(c.x, c.z, s);
            if (s.u < band(c.x, c.z, s.hw) + 12) continue;
            if (waterEdge(c.x, c.z, null) < 8 || fan(c.x, c.z, 140, floorY(c.x, c.z)) > floorY(c.x, c.z) - 1) continue;
            double d = c.dist(tree);
            double score = -Math.abs(d - 280) + (walkDistance(c.x, c.z) < 3 ? 40 : 0);
            if (score > bestScore) { bestScore = score; best = c; }
        }
        if (best == null) best = tree.add(P.dir(0).mul(TRUNK_CLEAR + 40));
        viewX = Math.floor(best.x) + .5;
        viewZ = Math.floor(best.z) + .5;
        viewY = floorY(viewX, viewZ) + 1;
        double dx = treeX - viewX, dz = treeZ - viewZ;
        viewYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        viewPitch = (float) -Math.toDegrees(Math.atan2(treeBaseY + 110 - (viewY + 1.62), Math.hypot(dx, dz)));
    }

    /** Highest fan surface at (x,z) for the given rim and floor heights, or -infinity away from every fan. */
    double fan(double x, double z, double rimY, double floor) {
        double best = Double.NEGATIVE_INFINITY;
        for (Ramp rp : ramps) {
            double t = ((x - rp.ax) * rp.dx + (z - rp.az) * rp.dz) / rp.len2;
            if (t < 0) continue;
            double tc = Math.min(1, t);
            double d = Math.max(0, Math.hypot(x - rp.ax - rp.dx * tc, z - rp.az - rp.dz * tc) - rp.halfWidth);
            best = Math.max(best, rimY + (floor - rimY) * .5 * (tc + Noise.smooth(tc)) - d * rp.side);
        }
        return best;
    }

    boolean onRamp(double x, double z, double margin) {
        for (Ramp rp : ramps) {
            double t = ((x - rp.ax) * rp.dx + (z - rp.az) * rp.dz) / rp.len2;
            if (t < -.02 || t > 1.02) continue;
            if (Math.hypot(x - rp.ax - rp.dx * t, z - rp.az - rp.dz * t) < rp.halfWidth + margin) return true;
        }
        return false;
    }

    private double measureExtent() {
        double e = 0;
        for (Cap c : caps) {
            e = Math.max(e, Math.hypot(c.ax - basin.x(), c.az - basin.z()) + c.ra);
            e = Math.max(e, Math.hypot(c.ax + c.dx - basin.x(), c.az + c.dz - basin.z()) + c.rb);
        }
        e += warpAmp + edgeAmp + outerBand + 8;
        if (spine) e = Math.max(e, Math.hypot(spineX - basin.x(), spineZ - basin.z()) + spineR);
        return e;
    }

    // ---------------------------------------------------------------- curves

    private static List<P> spline(List<P> c, double spacing) {
        List<P> out = new ArrayList<>();
        for (int i = 0; i < c.size() - 1; i++) {
            P p0 = c.get(Math.max(0, i - 1)), p1 = c.get(i), p2 = c.get(i + 1), p3 = c.get(Math.min(c.size() - 1, i + 2));
            int steps = Math.max(2, (int) Math.ceil(p1.dist(p2) / spacing));
            for (int s = 0; s < steps; s++) {
                double t = (double) s / steps, t2 = t * t, t3 = t2 * t;
                out.add(new P(
                    .5 * (2 * p1.x + (-p0.x + p2.x) * t + (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 + (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3),
                    .5 * (2 * p1.z + (-p0.z + p2.z) * t + (2 * p0.z - 5 * p1.z + 4 * p2.z - p3.z) * t2 + (-p0.z + 3 * p1.z - 3 * p2.z + p3.z) * t3)));
            }
        }
        out.add(c.get(c.size() - 1));
        return out;
    }

    private static void meander(List<P> pts, double amp, double wave, double phase) {
        double total = 0;
        double[] s = new double[pts.size()];
        for (int i = 1; i < pts.size(); i++) s[i] = total += pts.get(i).dist(pts.get(i - 1));
        List<P> base = new ArrayList<>(pts);
        for (int i = 1; i < pts.size() - 1; i++) {
            P tangent = base.get(i + 1).sub(base.get(i - 1)).unit();
            double taper = Noise.smooth(s[i] / 50) * Noise.smooth((total - s[i]) / 50);
            pts.set(i, base.get(i).add(tangent.left().mul(amp * taper * Math.sin(s[i] / wave * 6.283 + phase))));
        }
    }

    private static List<P> resample(List<P> pts, double spacing) {
        List<P> out = new ArrayList<>();
        out.add(pts.get(0));
        double carry = 0;
        for (int i = 1; i < pts.size(); i++) {
            P a = pts.get(i - 1), b = pts.get(i);
            double len = a.dist(b), t = spacing - carry;
            while (t <= len) {
                out.add(a.lerp(b, t / len));
                t += spacing;
            }
            carry = len - (t - spacing);
        }
        if (out.get(out.size() - 1).dist(pts.get(pts.size() - 1)) > .5) out.add(pts.get(pts.size() - 1));
        return out;
    }

    private static double rr(Random r, double lo, double hi) {
        return lo + r.nextDouble() * (hi - lo);
    }

    // ---------------------------------------------------------------- polyline with a coarse spatial index

    static final class Polyline {
        final double[] x, z, w;
        final int n;
        final double reach;
        private final Map<Long, int[]> grid = new HashMap<>();

        Polyline(List<P> pts, double[] widths, double reach) {
            n = pts.size();
            x = new double[n];
            z = new double[n];
            w = widths.clone();
            this.reach = reach;
            for (int i = 0; i < n; i++) { x[i] = pts.get(i).x; z[i] = pts.get(i).z; }
            Map<Long, List<Integer>> cells = new HashMap<>();
            for (int i = 0; i < Math.max(1, n - 1); i++) {
                int j = Math.min(i + 1, n - 1);
                int cx0 = (int) Math.floor((Math.min(x[i], x[j]) - reach) / 32), cx1 = (int) Math.floor((Math.max(x[i], x[j]) + reach) / 32);
                int cz0 = (int) Math.floor((Math.min(z[i], z[j]) - reach) / 32), cz1 = (int) Math.floor((Math.max(z[i], z[j]) + reach) / 32);
                for (int cx = cx0; cx <= cx1; cx++) for (int cz = cz0; cz <= cz1; cz++)
                    cells.computeIfAbsent(key(cx, cz), k -> new ArrayList<>()).add(i);
            }
            cells.forEach((k, v) -> grid.put(k, v.stream().mapToInt(Integer::intValue).toArray()));
        }

        private static long key(int cx, int cz) {
            return ((long) cx << 32) ^ (cz & 0xffffffffL);
        }

        /** Distance to the polyline, or +infinity beyond its reach. widthOut[0] receives the local half-width. */
        double distance(double px, double pz, double[] widthOut) {
            int[] segs = grid.get(key((int) Math.floor(px / 32), (int) Math.floor(pz / 32)));
            if (segs == null) return Double.POSITIVE_INFINITY;
            double best = Double.POSITIVE_INFINITY, bw = 0;
            for (int i : segs) {
                int j = Math.min(i + 1, n - 1);
                double dx = x[j] - x[i], dz = z[j] - z[i], l2 = dx * dx + dz * dz;
                double t = l2 == 0 ? 0 : Noise.clamp(((px - x[i]) * dx + (pz - z[i]) * dz) / l2, 0, 1);
                double d = Math.hypot(px - x[i] - t * dx, pz - z[i] - t * dz);
                if (d < best) { best = d; bw = w[i] + (w[j] - w[i]) * t; }
            }
            if (best > reach) return Double.POSITIVE_INFINITY;
            if (widthOut != null) widthOut[0] = bw;
            return best;
        }
    }

}
