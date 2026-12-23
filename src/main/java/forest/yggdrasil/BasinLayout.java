package forest.yggdrasil;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The seed-chosen plan of one basin, in world coordinates. The outline comes from a noise field sampled on a coarse
 * grid (like a vanilla biome), turned into a signed distance from the edge. Every chunk, the biome fill, the
 * structure filter and the locate command read the same plan, so neighbouring chunks always agree.
 * No Minecraft classes are used here.
 */
public final class BasinLayout {
    /** Outline rule: a lobed blob, or a winding valley that follows a noise contour. */
    public enum Archetype { LOBED, WINDING, PATCH }

    /** Vanilla biome at a column (any stable id per biome). Lets the patchwork outline follow real biome borders. */
    public interface Biomes {
        int at(int x, int z);
        /** 0 = dry land, 1 = shore water (beach, river, swamp), 2 = sea. Edges next to water get no raised ridge. */
        default int water(int x, int z) { return 0; }
    }

    /** Water class of a vanilla biome by its path name, the same rule in the game and in the offline tools. */
    public static int waterOf(String path) {
        if (path.contains("ocean")) return 2;
        if (path.contains("beach") || path.contains("river") || path.contains("swamp") || path.contains("shore")) return 1;
        return 0;
    }
    private static volatile Biomes biomes;
    private static volatile long biomeSeed;

    /** How biome water edges are detected: path-name heuristic (pre-1.2) or biome tags + path (1.2+). */
    public enum WaterRule { PATH, TAGS }

    /** Called when the Overworld loads. Clears cached layouts so none were built without the biome map. */
    private static volatile VillageSite.Rules worldRules = VillageSite.Rules.LEGACY;
    private static volatile WaterRule waterRule = WaterRule.PATH;

    /** Called when the Overworld loads and when a new world records its origin: how this world places towns. */
    public static void useRules(VillageSite.Rules r) {
        if (worldRules != r) {
            worldRules = r;
            CACHE.clear();
        }
    }

    /** Called when the Overworld loads and when a new world records its origin: how biome water edges are detected. */
    public static void useWaterRule(WaterRule r) {
        if (waterRule != r) {
            waterRule = r;
            CACHE.clear();
        }
    }

    static VillageSite.Rules rules() {
        return worldRules;
    }

    static WaterRule waterRule() {
        return waterRule;
    }

    /** Called when the Overworld unloads so no biome sampler or layout stays pinned across worlds. */
    static void clearWorldContext() {
        biomes = null;
        CACHE.clear();
    }

    static int cacheSize() {
        return CACHE.size();
    }

    public static void useBiomes(long seed, Biomes source) {
        biomeSeed = seed;
        biomes = source;
        CACHE.clear();
    }
    enum CliffStyle { STONE, TERRACOTTA }
    /** What surrounds the tree. Each outline only gets the centres that fit it (see the concept page). */
    public enum Center { MEADOW, LAKE, TERRACE, CENOTE, HORSESHOE, GORGE }
    private static final Center[] LOBED_CENTERS = {Center.MEADOW, Center.LAKE, Center.TERRACE, Center.CENOTE, Center.HORSESHOE};
    private static final Center[] PATCH_CENTERS = LOBED_CENTERS;
    private static final Center[] WINDING_CENTERS = {Center.MEADOW, Center.LAKE, Center.TERRACE, Center.GORGE};
    /** Marker pools returned by waterEdge for the lake and the walled sinkhole pool. */
    static final Pool LAKE = new Pool(0, 0, 0, 2), SINK = new Pool(0, 0, 0, 3);
    static final double ISLAND = TreeShape.TRUNK_R + 45;
    /** How far the gorge centre lifts the meadow above the water. */
    static final int GORGE_LIFT = 18;

    /** Blocks from the centre that any edit may reach; the centre sits at least 1,600 blocks inside its cell. */
    static final double MAX_EXTENT = 1560;
    /** How far the raised ridge (berm) may reach out from the outline. */
    static final double BERM_REACH = 175;
    /** Ridge edits stop this far from the edge of the basin's region, so a chunk never needs a neighbour's plan. */
    static final double REGION_PAD = 48;
    /** Creek, small trees and pools keep this far from the giant trunk axis. */
    static final double TRUNK_CLEAR = TreeShape.TRUNK_R + 30;
    /** Outline grid: 16 blocks a cell, 190 cells a side (about 3,000 blocks). */
    static final int G = 16, N = 190, HALF = N / 2;
    private static final double MAX_RADIUS = 1330;

    record P(double x, double z) {
        P add(P o) { return new P(x + o.x, z + o.z); }
        P sub(P o) { return new P(x - o.x, z - o.z); }
        P mul(double k) { return new P(x * k, z * k); }
        double len() { return Math.hypot(x, z); }
        double dist(P o) { return Math.hypot(x - o.x, z - o.z); }
        P unit() { double l = len(); return l < 1e-9 ? new P(1, 0) : new P(x / l, z / l); }
        P left() { return new P(-z, x); }
        P lerp(P o, double t) { return new P(x + (o.x - x) * t, z + (o.z - z) * t); }
        double angle() { return Math.atan2(z, x); }
        static P dir(double a) { return new P(Math.cos(a), Math.sin(a)); }
    }

    /** A walkable fan: full height at the rim end (a), floor height at the inner end (b). It only ever adds ground. */
    record Ramp(double ax, double az, double dx, double dz, double len2, double halfWidth, double side) {}

    record Pool(double x, double z, double r, int depth) {
        P center() { return new P(x, z); }
    }

    /** A waterfall: edge point on the outline and the unit normal pointing into the basin. */
    record Fall(double x, double z, double nx, double nz, double half, boolean sea) {
        Fall(double x, double z, double nx, double nz) { this(x, z, nx, nz, 3.2, false); }
    }

    /** A fallen log on the floor: start column, length along X or Z, rows side by side and layers, and its wood. */
    /** A fallen log: wood >= 0 a creek-bank log, LIMB the old Yggdrasil limb, BRIDGE a broken limb across a creek. deck
     *  is the fixed Y of the bottom layer for a bridge, or Integer.MIN_VALUE when the log follows the floor. */
    record Log(int x, int z, int len, boolean alongX, int rows, int layers, int wood, int deck) {
        static final int LIMB = -1, BRIDGE = -2;
        Log(int x, int z, int len, boolean alongX, int rows, int layers, int wood) {
            this(x, z, len, alongX, rows, layers, wood, Integer.MIN_VALUE);
        }
    }

    /** Shape sample: inside distance in blocks (positive inside) and the local half-width of the open ground. */
    static final class Shape { double u, hw; }

    static final int MAX_CACHE_ENTRIES = 256;

    private record Key(long seed, int gx, int gz, VillageSite.Rules rules, WaterRule water) {}
    private static final Map<Key, BasinLayout> CACHE = new ConcurrentHashMap<>();

    public static BasinLayout of(long seed, Basin basin) {
        VillageSite.Rules r = worldRules;
        WaterRule w = waterRule;
        Key key = new Key(seed, basin.gridX(), basin.gridZ(), r, w);
        BasinLayout layout = CACHE.get(key);
        if (layout != null) return layout;
        BasinLayout made = new BasinLayout(seed, basin, r);
        BasinLayout raced = CACHE.putIfAbsent(key, made);
        if (raced != null) return raced;
        if (CACHE.size() > MAX_CACHE_ENTRIES) {
            int toRemove = CACHE.size() - (MAX_CACHE_ENTRIES * 3 / 4);
            for (Key existing : CACHE.keySet()) {
                if (toRemove <= 0) break;
                if (!existing.equals(key) && CACHE.remove(existing) != null) toRemove--;
            }
        }
        return made;
    }

    public final Basin basin;
    public final Archetype type;
    final long seed;
    final boolean openMeadow;
    final CliffStyle style;
    public final Center center;
    double lakeR, lakeNoise, ringR, ringH;
    public final int waterY;
    final double cliffW, slopeW, outerBand;
    final int terraces;
    final double edgeAmp, rampWave, rampBias;
    /** Signed distance to the outline (blocks) and local half-width, at cell centres. */
    private final float[] sd = new float[N * N], hwg = new float[N * N];
    /** Distance (blocks) from each cell to the nearest shore or sea cell, and to the nearest sea cell. */
    private final float[] wetD = new float[N * N], seaD = new float[N * N];
    private final double gx0, gz0;
    int cells;

    final List<Ramp> ramps = new ArrayList<>();
    final List<Pool> pools = new ArrayList<>();
    final List<Fall> falls = new ArrayList<>();
    final List<Polyline> creeks = new ArrayList<>();
    final List<Polyline> walkways = new ArrayList<>();
    final List<Double> approaches = new ArrayList<>();
    public double treeX, treeZ;
    public final int treeBaseY;
    final double treeAngle;
    public double viewX, viewZ;
    public int viewY;
    public float viewYaw, viewPitch;
    String[] palette;
    double[] paletteWeight;
    double extent;
    private volatile TreeShape tree;
    private volatile List<Log> logs;
    private volatile List<Boulder> boulders;
    private final boolean villageRoll;
    /** The town rules this layout was planned with. */
    final VillageSite.Rules rules;
    /** The world seed (the field seed is a mix of it). */
    final long worldSeed;
    private volatile VillageSite village;
    private volatile boolean villageSearched;

    /** A mossy boulder by a root, centred at (x, y, z) on the floor; the root drawn later grows over part of it. */
    record Boulder(int x, int y, int z, double r) {}
    /** Sea waterfall, or null: the channel runs from the fall point at the rim outward along (-nx,-nz) for seaLen blocks. */
    Fall seaFall;
    double seaLen;
    /** Half widths tried for a giant sea fall, widest first, and how far its lip may curve off the fall point. */
    private static final double[] WIDE_HALVES = {48, 40, 32, 24, 20};
    static final double LIP_CURVE = 30;
    /** Rocks standing on the lip of a giant fall as {offset along the lip, half width}; empty for ordinary falls. */
    final List<double[]> seaRocks = new ArrayList<>();
    /** Plunge pools along a giant fall's curtain, added once the creeks have taken their start pools. */
    final List<Pool> seaPools = new ArrayList<>();
    final double regionX0, regionZ0;

    private BasinLayout(long worldSeed, Basin basin, VillageSite.Rules rules) {
        this.basin = basin;
        this.rules = rules;
        this.worldSeed = worldSeed;
        openMeadow = Noise.hash(worldSeed ^ 0x4D4541444F57L, basin.gridX(), basin.gridZ()) < 0;
        this.seed = Noise.mix(worldSeed ^ 0x5947474452L);
        villageRoll = VillageSite.rolls(worldSeed, basin, rules);
        Random r = new Random(Noise.hash(worldSeed ^ 0x4C41594FL, basin.gridX(), basin.gridZ()));
        type = Archetype.values()[(int) (Noise.unit(Noise.hash(worldSeed ^ 0x54595045L, basin.gridX(), basin.gridZ())) * 3)];
        style = Noise.unit(Noise.hash(worldSeed ^ 0x434C4946L, basin.gridX(), basin.gridZ())) < .5 ? CliffStyle.STONE : CliffStyle.TERRACOTTA;
        Center[] fits = type == Archetype.WINDING ? WINDING_CENTERS : type == Archetype.PATCH ? PATCH_CENTERS : LOBED_CENTERS;
        center = fits[(int) (Noise.unit(Noise.hash(worldSeed ^ 0x43454E54L, basin.gridX(), basin.gridZ())) * fits.length)];
        waterY = 4 + r.nextInt(3);
        treeBaseY = waterY + (center == Center.GORGE ? GORGE_LIFT + 2 : 2);
        cliffW = 6 + r.nextInt(6);
        slopeW = 46 + r.nextInt(26);
        outerBand = 28 + r.nextInt(13);
        terraces = 2 + r.nextInt(3);
        edgeAmp = rr(r, 4, 8);
        rampWave = rr(r, 95, 140);
        rampBias = style == CliffStyle.TERRACOTTA ? .18 : .12;
        treeAngle = r.nextDouble() * Math.PI * 2;
        gx0 = basin.x() - HALF * G;
        gz0 = basin.z() - HALF * G;

        regionX0 = Math.floorDiv(basin.x(), Basin.CELL) * (double) Basin.CELL;
        regionZ0 = Math.floorDiv(basin.z(), Basin.CELL) * (double) Basin.CELL;
        Biomes bio = biomes != null && biomeSeed == worldSeed ? biomes : null;
        boolean[] inside = outline(bio);
        distances(inside);
        waterFields(bio);
        placeTree(inside, r);
        if (center == Center.LAKE) { lakeR = rr(r, 330, 420); lakeNoise = 70; }
        if (center == Center.CENOTE) { ringR = rr(r, 230, 280); lakeR = ringR - 3; lakeNoise = 0; ringH = rr(r, 14, 20); }
        P pond = placePond(r);
        // Own hash and no draws from r, so basins without a sea fall keep the layout they had before.
        boolean seaRoll = Noise.unit(Noise.hash(worldSeed ^ 0x5345414641L, basin.gridX(), basin.gridZ())) < .25;
        if (seaRoll && bio != null) placeSeaFall(inside, bio);
        placeFalls(inside, r);
        // Fans first, so the creeks know where the walkable slopes are and route round them.
        placeRamps(inside, r);
        for (int i = 0; i < falls.size(); i++) creek(gridPath(pools.get(i).center(), pond, 3), r, i == 0, rr(r, 13, 18));
        pools.addAll(seaPools);
        if (style == CliffStyle.STONE) {
            palette = new String[] {"birch", "super_birch_bees_0002", "oak", "fancy_oak"};
            paletteWeight = new double[] {.28, .14, .32, .26};
        } else {
            palette = new String[] {"oak", "acacia", "fancy_oak"};
            paletteWeight = new double[] {.35, .35, .3};
        }
        extent = measureExtent(inside);
        chooseView();
    }

    // ---------------------------------------------------------------- outline grid

    private int at(int i, int j) { return j * N + i; }

    private boolean[] outline(Biomes bio) {
        if (type == Archetype.PATCH && bio != null) {
            boolean[] patch = patchwork(bio);
            if (patch != null) return patch;
        }
        float[] field = new float[N * N];
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            double ci = i - HALF + .5, cj = j - HALF + .5;
            boolean winding = type == Archetype.WINDING;
            double dx = ci / (N * (winding ? .5 : .44)), dz = cj / (N * (winding ? .5 : .44));
            double r2 = dx * dx + dz * dz, f;
            // World cell coordinates, so every basin samples its own patch of noise.
            double wi = gx0 / G + i, wj = gz0 / G + j;
            if (!winding) {
                f = .5 + .5 * Noise.fbm(seed + 101, wi, wj, 24, 4) - r2 * .5;
            } else {
                double v = .5 + .5 * Noise.fbm(seed + 102, wi, wj, 48, 3), ridge = 1 - Math.abs(v - .5) * 2;
                f = ridge - r2 * .32 + .11 * Noise.fbm(seed + 103, wi, wj, 16, 2);
            }
            if (Math.hypot(ci, cj) * G > MAX_RADIUS) f = -9;
            field[at(i, j)] = (float) f;
        }
        int lo = type == Archetype.WINDING ? 6200 : 7400, hi = type == Archetype.WINDING ? 8600 : 9800;
        // Bisection on the threshold until the open area is a big biome: 1.6 to 2.5 million square blocks.
        double tLo = -1, tHi = 1.5, t = .5;
        boolean[] best = null;
        for (int k = 0; k < 28; k++) {
            t = (tLo + tHi) / 2;
            boolean[] m = new boolean[N * N];
            for (int q = 0; q < m.length; q++) m[q] = field[q] > t;
            m = largest(smooth(smooth(m)));
            best = m;
            if (cells < lo) tHi = t; else if (cells > hi) tLo = t; else break;
        }
        fillSmallHoles(best, 12);
        return best;
    }

    /**
     * Patchwork outline: the biome under the centre plus the two biomes it borders most, cut by a soft noise blob, so
     * long stretches of the rim run along real biome borders. Returns null when those biomes are too small.
     */
    private boolean[] patchwork(Biomes bio) {
        int[] id = new int[N * N];
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++)
            id[at(i, j)] = bio.at((int) (gx0 + (i + .5) * G), (int) (gz0 + (j + .5) * G));
        int home = id[at(HALF, HALF)];
        Map<Integer, Integer> border = new HashMap<>();
        for (int j = 1; j < N - 1; j++) for (int i = 1; i < N - 1; i++) {
            if (Math.hypot(i - HALF, j - HALF) > 55 || id[at(i, j)] != home) continue;
            for (int[] d : N4) {
                int o = id[at(i + d[0], j + d[1])];
                if (o != home) border.merge(o, 1, Integer::sum);
            }
        }
        Set<Integer> chosen = new HashSet<>();
        chosen.add(home);
        border.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(2).forEach(e -> chosen.add(e.getKey()));
        float[] field = new float[N * N];
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            double ci = i - HALF + .5, cj = j - HALF + .5, dx = ci / (N * .46), dz = cj / (N * .46);
            double f = .5 + .5 * Noise.fbm(seed + 104, gx0 / G + i, gz0 / G + j, 30, 3) - (dx * dx + dz * dz) * .35;
            if (Math.hypot(ci, cj) * G > MAX_RADIUS || !chosen.contains(id[at(i, j)])) f = -9;
            field[at(i, j)] = (float) f;
        }
        double tLo = -1, tHi = 1.5;
        boolean[] best = null;
        for (int k = 0; k < 28; k++) {
            double t = (tLo + tHi) / 2;
            boolean[] m = new boolean[N * N];
            for (int q = 0; q < m.length; q++) m[q] = field[q] > t;
            best = largest(smooth(smooth(m)));
            if (cells < 7400) tHi = t; else if (cells > 9800) tLo = t; else break;
        }
        if (cells < 5600) return null;
        fillSmallHoles(best, 12);
        return best;
    }

    private boolean[] smooth(boolean[] m) {
        boolean[] o = new boolean[m.length];
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            int s = 0;
            for (int b = -1; b <= 1; b++) for (int a = -1; a <= 1; a++) {
                int x = i + a, z = j + b;
                if (x >= 0 && z >= 0 && x < N && z < N && m[at(x, z)]) s++;
            }
            o[at(i, j)] = s >= 5;
        }
        return o;
    }

    /** Keeps the largest 4-connected component and records its size in {@link #cells}. */
    private boolean[] largest(boolean[] m) {
        int[] label = new int[m.length];
        Arrays.fill(label, -1);
        int bestId = -1, bestN = 0, id = 0;
        int[] stack = new int[m.length];
        for (int s = 0; s < m.length; s++) {
            if (!m[s] || label[s] >= 0) continue;
            int sp = 0, n = 0;
            stack[sp++] = s;
            label[s] = id;
            while (sp > 0) {
                int c = stack[--sp];
                n++;
                int x = c % N, z = c / N;
                for (int[] d : N4) {
                    int nx = x + d[0], nz = z + d[1];
                    if (nx < 0 || nz < 0 || nx >= N || nz >= N) continue;
                    int q = at(nx, nz);
                    if (m[q] && label[q] < 0) { label[q] = id; stack[sp++] = q; }
                }
            }
            if (n > bestN) { bestN = n; bestId = id; }
            id++;
        }
        boolean[] o = new boolean[m.length];
        for (int q = 0; q < m.length; q++) o[q] = label[q] == bestId;
        cells = bestN;
        return o;
    }

    /** Enclosed patches of outside smaller than min cells become basin floor; larger ones stay as forest islands. */
    private void fillSmallHoles(boolean[] m, int min) {
        boolean[] seen = new boolean[m.length];
        int[] stack = new int[m.length];
        List<Integer> patch = new ArrayList<>();
        for (int s = 0; s < m.length; s++) {
            if (m[s] || seen[s]) continue;
            int sp = 0;
            boolean edge = false;
            patch.clear();
            stack[sp++] = s;
            seen[s] = true;
            while (sp > 0) {
                int c = stack[--sp];
                patch.add(c);
                int x = c % N, z = c / N;
                if (x == 0 || z == 0 || x == N - 1 || z == N - 1) edge = true;
                for (int[] d : N4) {
                    int nx = x + d[0], nz = z + d[1];
                    if (nx < 0 || nz < 0 || nx >= N || nz >= N) continue;
                    int q = at(nx, nz);
                    if (!m[q] && !seen[q]) { seen[q] = true; stack[sp++] = q; }
                }
            }
            if (!edge && patch.size() < min) for (int c : patch) { m[c] = true; cells++; }
        }
    }

    private static final int[][] N4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Chamfer distance to the other side, in cells, then signed distance in blocks and local half-width. */
    private void distances(boolean[] inside) {
        float[] din = chamfer(inside, true), dout = chamfer(inside, false);
        for (int q = 0; q < sd.length; q++) sd[q] = (float) ((inside[q] ? din[q] - .5 : -(dout[q] - .5)) * G);
        float[] tmp = new float[sd.length];
        int rad = 4;
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            float m = 0;
            for (int a = -rad; a <= rad; a++) { int x = i + a; if (x >= 0 && x < N) m = Math.max(m, sd[at(x, j)]); }
            tmp[at(i, j)] = m;
        }
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            float m = 0;
            for (int b = -rad; b <= rad; b++) { int z = j + b; if (z >= 0 && z < N) m = Math.max(m, tmp[at(i, z)]); }
            hwg[at(i, j)] = Math.max(20, m);
        }
    }

    private float[] chamfer(boolean[] inside, boolean measureInside) {
        float[] d = new float[N * N];
        float big = 1e6f;
        for (int q = 0; q < d.length; q++) d[q] = inside[q] == measureInside ? big : 0;
        float a = 1, b = 1.4142f;
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            int q = at(i, j);
            if (d[q] == 0) continue;
            float v = d[q];
            if (i > 0) v = Math.min(v, d[q - 1] + a);
            if (j > 0) v = Math.min(v, d[q - N] + a);
            if (i > 0 && j > 0) v = Math.min(v, d[q - N - 1] + b);
            if (i < N - 1 && j > 0) v = Math.min(v, d[q - N + 1] + b);
            d[q] = v;
        }
        for (int j = N - 1; j >= 0; j--) for (int i = N - 1; i >= 0; i--) {
            int q = at(i, j);
            if (d[q] == 0) continue;
            float v = d[q];
            if (i < N - 1) v = Math.min(v, d[q + 1] + a);
            if (j < N - 1) v = Math.min(v, d[q + N] + a);
            if (i < N - 1 && j < N - 1) v = Math.min(v, d[q + N + 1] + b);
            if (i > 0 && j < N - 1) v = Math.min(v, d[q + N - 1] + b);
            d[q] = v;
        }
        // Cells outside the grid count as outside the basin.
        if (measureInside) for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            int edge = Math.min(Math.min(i, j), Math.min(N - 1 - i, N - 1 - j)) + 1;
            d[at(i, j)] = Math.min(d[at(i, j)], edge);
        }
        return d;
    }

    private double bilinear(float[] g, double x, double z, double outside) {
        double fi = (x - gx0) / G - .5, fj = (z - gz0) / G - .5;
        int i = (int) Math.floor(fi), j = (int) Math.floor(fj);
        if (i < 0 || j < 0 || i >= N - 1 || j >= N - 1) return outside;
        double u = fi - i, v = fj - j;
        double a = g[at(i, j)], b = g[at(i + 1, j)], c = g[at(i, j + 1)], d = g[at(i + 1, j + 1)];
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
    }

    private P cellCenter(int q) {
        return new P(gx0 + (q % N + .5) * G, gz0 + (q / N + .5) * G);
    }

    private int cellOf(P p) {
        int i = (int) Math.floor((p.x - gx0) / G), j = (int) Math.floor((p.z - gz0) / G);
        return at(Math.max(0, Math.min(N - 1, i)), Math.max(0, Math.min(N - 1, j)));
    }

    // ---------------------------------------------------------------- feature placement

    private void placeTree(boolean[] inside, Random r) {
        float max = 0;
        for (float v : sd) max = Math.max(max, v);
        List<Integer> wide = new ArrayList<>();
        for (int q = 0; q < sd.length; q++) if (inside[q] && sd[q] >= max * .9) wide.add(q);
        P t = cellCenter(wide.get(r.nextInt(wide.size())));
        treeX = t.x;
        treeZ = t.z;
    }

    /** Pond the creeks run to: beside the trunk, never under it. */
    private P placePond(Random r) {
        P tree = tree2();
        double start = r.nextDouble() * Math.PI * 2;
        P best = null;
        double bestU = Double.NEGATIVE_INFINITY;
        // First ring that has deep enough ground wins; otherwise the deepest candidate seen. Never outside the outline.
        for (double rad = TRUNK_CLEAR + 90; rad <= TRUNK_CLEAR + 260; rad += 30) {
            for (int k = 0; k < 16; k++) {
                P p = tree.add(P.dir(start + k * Math.PI / 8).mul(rad));
                double u = inside(p.x, p.z);
                if (u > 90) return p;
                if (u > bestU) { bestU = u; best = p; }
            }
        }
        return best;
    }

    /** Two or three waterfalls on the outline, far from the tree and from each other. */
    private void placeFalls(boolean[] inside, Random r) {
        boolean shoe = center == Center.HORSESHOE;
        int want = shoe ? 5 : 2 + r.nextInt(2);
        List<Integer> edge = edgeCells(inside);
        List<P> chosen = new ArrayList<>();
        if (seaFall != null) { chosen.add(new P(seaFall.x(), seaFall.z())); want = Math.max(1, want - 1); }
        P tree = tree2();
        // Horseshoe: a curtain of falls on the stretch of wall nearest the tree.
        double facing = 0;
        if (shoe) {
            double nd = Double.MAX_VALUE;
            for (int q : edge) { P c = cellCenter(q); double d = c.dist(tree); if (d < nd && d > 250) { nd = d; facing = c.sub(tree).angle(); } }
        }
        for (int n = 0; n < want; n++) {
            int best = -1;
            double bestScore = -1;
            for (int q : edge) {
                P c = cellCenter(q);
                double dt = c.dist(tree);
                if (dt < (shoe ? 250 : 450)) continue;
                double sep = Double.MAX_VALUE;
                for (P o : chosen) sep = Math.min(sep, c.dist(o));
                if (sep < (shoe ? 80 : 600)) continue;
                if (shoe) {
                    double da = Math.abs(Math.atan2(Math.sin(c.sub(tree).angle() - facing), Math.cos(c.sub(tree).angle() - facing)));
                    if (da > 1.25 || dt > 800) continue;
                    double score = -Math.abs(sep == Double.MAX_VALUE ? 0 : sep - 110) - dt * .3 + r.nextDouble() * 40;
                    if (score > bestScore || best < 0) { bestScore = score; best = q; }
                    continue;
                }
                double score = Math.min(sep, 1500) + dt * .5 + r.nextDouble() * 120;
                if (score > bestScore) { bestScore = score; best = q; }
            }
            if (best < 0) break;
            P c = cellCenter(best);
            chosen.add(c);
            P in = inland(c);
            P out = c.dist(in) > 1 ? c.sub(in).unit() : gradient(c).mul(-1);
            P w = edge(in, out);
            P nrm = inward(w.sub(out.mul(4)));
            falls.add(new Fall(w.x, w.z, nrm.x, nrm.z));
            pools.add(new Pool(w.x + nrm.x * 8, w.z + nrm.z * 8, 8, 3));
        }
    }

    /** Two or three fans on grassy stretches of the outline, away from the waterfalls; each gets a path to the tree. */
    private void placeRamps(boolean[] inside, Random r) {
        int want = 2 + r.nextInt(2);
        List<Integer> edge = edgeCells(inside);
        List<P> chosen = new ArrayList<>();
        P tree = tree2();
        for (int n = 0; n < want; n++) {
            int best = -1;
            double bestScore = -1e9;
            for (int q : edge) {
                P c = cellCenter(q);
                double sep = Double.MAX_VALUE;
                for (P o : chosen) sep = Math.min(sep, c.dist(o));
                double fall = Double.MAX_VALUE;
                for (Fall f : falls) fall = Math.min(fall, Math.hypot(c.x - f.x, c.z - f.z));
                if (sep < 500 || fall < 300 || c.dist(tree) < 300) continue;
                double score = Math.min(sep, 1200) + rampiness(c.x, c.z) * 300 + r.nextDouble() * 150;
                if (score > bestScore) { bestScore = score; best = q; }
            }
            if (best < 0) break;
            P c = cellCenter(best);
            chosen.add(c);
            P in = inland(c);
            P out = c.dist(in) > 1 ? c.sub(in).unit() : gradient(c).mul(-1);
            P e = edge(in, out);
            double inner = rr(r, 150, 185);
            P a = e.add(out.mul(2)), b = e.sub(out.mul(inner));
            double dx = b.x - a.x, dz = b.z - a.z;
            ramps.add(new Ramp(a.x, a.z, dx, dz, dx * dx + dz * dz, rr(r, 30, 40), .95));
            List<P> ctl = new ArrayList<>();
            ctl.add(e.sub(out.mul(3)));
            ctl.addAll(gridPath(b, tree, TreeShape.TRUNK_R + 80));
            walkway(ctl, r);
        }
    }

    private List<Integer> edgeCells(boolean[] inside) {
        List<Integer> out = new ArrayList<>();
        for (int q = 0; q < sd.length; q++) if (inside[q] && sd[q] < G) out.add(q);
        return out;
    }

    /** Gradient of the signed distance (points inward), unit length. */
    private P gradient(P p) {
        double e = G;
        return new P(bilinear(sd, p.x + e, p.z, 0) - bilinear(sd, p.x - e, p.z, 0),
            bilinear(sd, p.x, p.z + e, 0) - bilinear(sd, p.x, p.z - e, 0)).unit();
    }

    /**
     * Cheapest route over the cell grid from a to b that never leaves the outline (Dijkstra on inside cells, steps
     * near the edge cost more). Returns sparse control points ending at b, or at the last cell within stop blocks.
     */
    private List<P> gridPath(P a, P b, double stop) {
        int from = cellOf(a), goal = cellOf(b);
        if (sd[from] <= 0) from = nearestInside(from);
        if (sd[goal] <= 0) goal = nearestInside(goal);
        double[] cost = new double[N * N];
        int[] prev = new int[N * N];
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        Arrays.fill(prev, -1);
        PriorityQueue<double[]> open = new PriorityQueue<>(Comparator.comparingDouble(e -> e[0]));
        cost[from] = 0;
        open.add(new double[] {0, from});
        int gi = goal % N, gj = goal / N, end = -1;
        while (!open.isEmpty()) {
            double[] e = open.poll();
            int c = (int) e[1];
            if (e[0] > cost[c]) continue;
            int ci = c % N, cj = c / N;
            if (c == goal || Math.hypot(ci - gi, cj - gj) * G <= stop && stop > G * 3) { end = c; break; }
            for (int db = -1; db <= 1; db++) for (int da = -1; da <= 1; da++) {
                if (da == 0 && db == 0) continue;
                int ni = ci + da, nj = cj + db;
                if (ni < 0 || nj < 0 || ni >= N || nj >= N) continue;
                int q = at(ni, nj);
                if (sd[q] <= 0) continue;
                double depth = sd[q] / G, step = Math.hypot(da, db) * (1 + 6 / Math.max(.5, depth) + (depth < 2.5 ? 8 : 0));
                if (cost[c] + step < cost[q]) { cost[q] = cost[c] + step; prev[q] = c; open.add(new double[] {cost[q], q}); }
            }
        }
        if (end < 0) end = from;
        List<Integer> cellsOnPath = new ArrayList<>();
        for (int c = end; c >= 0; c = prev[c]) cellsOnPath.add(c);
        Collections.reverse(cellsOnPath);
        List<P> out = new ArrayList<>();
        out.add(a);
        for (int k = 3; k < cellsOnPath.size() - 2; k += 4) out.add(cellCenter(cellsOnPath.get(k)));
        out.add(end == goal && stop <= G * 3 ? b : cellCenter(end));
        return out;
    }

    private int nearestInside(int q) {
        int best = q;
        double bd = Double.MAX_VALUE;
        int qi = q % N, qj = q / N;
        for (int c = 0; c < sd.length; c++) {
            if (sd[c] <= G) continue;
            double d = Math.hypot(c % N - qi, c / N - qj);
            if (d < bd) { bd = d; best = c; }
        }
        return best;
    }

    // ---------------------------------------------------------------- queries

    /** Inside distance in blocks: positive inside the outline, negative outside. */
    double inside(double x, double z) {
        // Edge wiggle fades in narrow necks so it can never pinch an open passage shut.
        double amp = edgeAmp * Noise.clamp((bilinear(hwg, x, z, 20) - 20) / 60, .2, 1);
        return bilinear(sd, x, z, -10000) + amp * Noise.fbm(seed + 13, x, z, 70, 2);
    }

    void shape(double x, double z, Shape out) {
        out.u = inside(x, z);
        out.hw = bilinear(hwg, x, z, 20);
    }

    /** 0 = sheer cliff, 1 = grassy slope. Waterfalls always fall down a sheer face. */
    double rampiness(double x, double z) {
        double n = Noise.fbm(seed + 21, x, z, rampWave, 2);
        double r = Noise.smooth((n - rampBias) / .22 + .5);
        return r * Noise.smooth((waterfallDistance(x, z) - 18) / 18);
    }

    /** Width of the cliff or slope band measured inward from the outline. */
    double band(double x, double z, double hw) {
        if (waterfallDistance(x, z) < 16) return 2;
        if (center == Center.TERRACE) return Math.max(cliffW, Math.min(150, .6 * hw));
        double slope = Math.max(cliffW, Math.min(slopeW, .55 * hw));
        return cliffW + (slope - cliffW) * rampiness(x, z);
    }

    int floorY(double x, double z) {
        double n = Noise.fbm(seed + 31, x, z, 95, 2);
        return waterY + (center == Center.GORGE ? GORGE_LIFT : 0) + (int) Math.round(Noise.clamp(1.4 + 2.8 * n, 0, 4));
    }

    /** Distance to the nearest waterfall edge point. */
    double waterfallDistance(double x, double z) {
        double best = Double.POSITIVE_INFINITY;
        for (Fall f : falls) best = Math.min(best, Math.max(0, Math.hypot(x - f.x, z - f.z) - (f.half - 3.2)));
        return best;
    }

    /** Distance to the edge of open water (creek or pool); negative inside. pool[0] is set when a pool is closest. */
    double waterEdge(double x, double z, Pool[] pool) {
        double[] w = new double[1];
        double e = Double.POSITIVE_INFINITY;
        for (Polyline c : creeks) {
            double d = c.distance(x, z, w);
            if (d != Double.POSITIVE_INFINITY) e = Math.min(e, d - w[0]);
        }
        if (pool != null) pool[0] = null;
        for (Pool p : pools) {
            double ep = Math.hypot(x - p.x, z - p.z) - p.r;
            if (ep < e) { e = ep; if (pool != null) pool[0] = p; }
        }
        if (lakeR > 0) {
            double dt = Math.hypot(x - treeX, z - treeZ);
            if (dt < lakeR + lakeNoise + 12) {
                double el = Math.max(dt - (lakeR + lakeNoise * Noise.fbm(seed + 141, x, z, 160, 2)), ISLAND - dt);
                if (el < e) {
                    Shape s = new Shape();
                    shape(x, z, s);
                    el = Math.max(el, band(x, z, s.hw) + 15 - s.u);
                    if (el < e) { e = el; if (pool != null) pool[0] = center == Center.CENOTE ? SINK : LAKE; }
                }
            }
        }
        return e;
    }

    /** Height of the stone ring round the sinkhole pool, or -infinity; gaps are left for paths and creeks. */
    double ringWall(double x, double z, double floor) {
        if (center != Center.CENOTE) return Double.NEGATIVE_INFINITY;
        double d = Math.hypot(x - treeX, z - treeZ) - ringR;
        if (d < 0 || d > 40) return Double.NEGATIVE_INFINITY;
        if (walkDistance(x, z) < 9) return Double.NEGATIVE_INFINITY;
        double[] w = new double[1];
        for (Polyline c : creeks) { double cd = c.distance(x, z, w); if (cd != Double.POSITIVE_INFINITY && cd - w[0] < 9) return Double.NEGATIVE_INFINITY; }
        return floor + ringH * (d < 3 ? 1 : 1 - Noise.smooth((d - 3) / 30));
    }

    double walkDistance(double x, double z) {
        double best = Double.POSITIVE_INFINITY;
        for (Polyline w : walkways) best = Math.min(best, w.distance(x, z, null));
        return best;
    }

    /** No rock spine in the biome-shaped layouts; kept so the terrain planner stays general. */
    double spineY(double x, double z, int sea) {
        return Integer.MIN_VALUE;
    }

    boolean nearSpine(double x, double z, double margin) {
        return false;
    }

    /** True when a column at (x,z) may be edited: inside the outline or the outer ridge band. */
    boolean inZone(double x, double z, double margin) {
        if (Math.hypot(x - basin.x(), z - basin.z()) > extent + margin) return false;
        return inside(x, z) >= -(Math.max(outerBand, BERM_REACH) + margin) || seaChannel(x, z) < seaHalf() + margin + 4;
    }

    /**
     * Where vanilla structures may not start: the basin, the crest strip of the ridge (so no house hangs over the
     * cliff) and the sea channel. Villages on the outer slope stay, set on the raised ground (Worldgen.baseHeight).
     */
    boolean structureZone(double x, double z, double margin) {
        if (Math.hypot(x - basin.x(), z - basin.z()) > extent + margin) return false;
        return inside(x, z) >= -(Math.max(outerBand, 40) + margin) || seaChannel(x, z) < seaHalf() + margin + 4;
    }

    // ---------------------------------------------------------------- raised ridge and sea channel

    /** Distance from (x,z) to the edge of this basin's region. */
    double regionEdge(double x, double z) {
        return Math.min(Math.min(x - regionX0, regionX0 + Basin.CELL - x), Math.min(z - regionZ0, regionZ0 + Basin.CELL - z));
    }

    /** Blocks to the nearest shore or sea water by biome (grid accuracy), or a large value when none is near. */
    double wetDistance(double x, double z) {
        return bilinear(wetD, x, z, 1e4);
    }

    /** Crest height of the ridge: 80 to 90 at sea level 63, dipping to a pass at the top of every fan. */
    double crestY(double x, double z, int sea) {
        double crest = sea + 17 + 10 * Noise.smooth(.5 + .75 * Noise.fbm(seed + 201, x, z, 320, 2));
        double pass = Double.POSITIVE_INFINITY;
        for (Ramp rp : ramps) pass = Math.min(pass, Math.hypot(x - rp.ax, z - rp.az));
        double low = sea + 10;
        return crest + (low - crest) * (1 - Noise.smooth((pass - 40) / 150));
    }

    /**
     * Blocks the ridge lifts a column by, given its vanilla top and the outside distance d (0 on the outline). Fades
     * out near shore water, never goes above the crest, and is cut lower only where the region edge is close.
     */
    double bermLift(double x, double z, double d, int topY, int sea) {
        if (d >= BERM_REACH) return 0;
        double h = crestY(x, z, sea) - topY;
        if (h <= 0) return 0;
        double w = Noise.smooth((wetDistance(x, z) - 16) / 100);
        if (w <= 0) return 0;
        double slope = 1 / (4 + 2 * (.5 + .5 * Noise.fbm(seed + 203, x, z, 200, 1)));
        double t = d * slope / h;
        if (t >= 1) return 0;
        double p = 1 - .5 * (t + Noise.smooth(t));
        double cap = Math.max(0, (regionEdge(x, z) - REGION_PAD) * .45);
        return w * Math.min(h * p, cap);
    }

    /** True when the region edge, not the wanted slope, limits the ridge at (x,z). For the QA tools. */
    public boolean bermCapped(double x, double z, double d, int topY, int sea) {
        double h = crestY(x, z, sea) - topY;
        return h > 0 && (regionEdge(x, z) - REGION_PAD) * .45 < h;
    }

    /**
     * Sideways distance to the sea channel axis, scaled so the channel is everything below seaHalf(); +infinity away
     * from it. The channel runs from 3 blocks inside the rim out to the sea and widens toward its mouth.
     */
    double seaChannel(double x, double z) {
        Fall f = seaFall;
        if (f == null) return Double.POSITIVE_INFINITY;
        double dx = x - f.x(), dz = z - f.z();
        double along = -(dx * f.nx() + dz * f.nz());   // positive outward
        boolean wide = wideSeaFall();
        if (along < (wide ? -LIP_CURVE - 2 : -3) || along > seaLen) return Double.POSITIVE_INFINITY;
        double side = Math.abs(dx * -f.nz() + dz * f.nx());
        double out = Noise.clamp(along / 10, 0, 1);
        double widen = 1 + (wide ? .1 : .35) * Noise.clamp(along / seaLen, 0, 1) + (wide ? .04 : .12) * out * Noise.fbm(seed + 215, x, z, 40, 1);
        // At the lip the notch is a little narrower than the falling sheet, so all of it pours over the sheet.
        if (side > f.half() * 1.6 + 4) return side;
        double u = inside(x, z);
        // A giant fall's lip curves: near the rim only the stretch under the curtain is opened, so no water stands
        // behind a face nothing pours over.
        if (wide && u > -3 && Math.hypot(x - f.x() - f.nx() * 1.4, z - f.z() - f.nz() * 1.4) > f.half()) return Double.POSITIVE_INFINITY;
        return side / widen + 1.6 * (1 - Noise.clamp(-u / 6, 0, 1));
    }

    boolean wideSeaFall() {
        return seaFall != null && seaFall.half() >= WIDE_HALVES[WIDE_HALVES.length - 1];
    }

    /** Width of the sea waterfall's lip in blocks, 0 without one. For the QA tools. */
    public int seaWidth() {
        return (int) Math.round(2 * seaHalf());
    }

    /** Whether (x,z), on the rim lip of a giant fall, is one of the rocks that part its curtain. */
    boolean seaRock(double x, double z) {
        if (seaRocks.isEmpty()) return false;
        Fall f = seaFall;
        double dx = x - f.x(), dz = z - f.z(), lat = dx * -f.nz() + dz * f.nx(), along = -(dx * f.nx() + dz * f.nz());
        if (Math.abs(along) > LIP_CURVE + 6) return false;
        for (double[] rock : seaRocks)
            if (Math.abs(lat - rock[0]) < rock[1]) {
                double u = inside(x, z);
                return u > -4 - Noise.fbm(seed + 217, x, z, 6, 1) && u < 2;
            }
        return false;
    }

    double seaHalf() {
        return seaFall == null ? 0 : seaFall.half();
    }

    private void waterFields(Biomes bio) {
        boolean[] wet = new boolean[N * N], sea = new boolean[N * N];
        if (bio != null) for (int q = 0; q < sd.length; q++) {
            if (sd[q] < -420 || sd[q] > 64) continue;
            P c = cellCenter(q);
            int w = bio.water((int) c.x, (int) c.z);
            wet[q] = w > 0;
            sea[q] = w == 2;
        }
        float[] a = chamfer(wet, false), b = chamfer(sea, false);
        for (int q = 0; q < sd.length; q++) {
            // Without the biome map nothing is known about water, so no ridge is raised anywhere (wetD = 0).
            if (bio == null) { wetD[q] = 0; seaD[q] = 1e4f; continue; }
            wetD[q] = a[q] >= 1e5f ? 1e4f : (float) (a[q] * G);
            seaD[q] = b[q] >= 1e5f ? 1e4f : (float) (b[q] * G);
        }
    }

    /**
     * One wide waterfall where sea water comes within reach of the rim: the closest stretch of edge to the sea, far
     * from the tree. The sea pours through a notch, falls into a deep plunge pool and runs on as the main river.
     */
    private void placeSeaFall(boolean[] inside, Biomes bio) {
        P tree = tree2();
        int best = -1;
        double bestScore = Double.MAX_VALUE;
        for (int q : edgeCells(inside)) {
            if (seaD[q] > 64) continue;   // sea right at the rim, not just somewhere nearby
            P c = cellCenter(q);
            if (c.dist(tree) < 450) continue;
            double score = seaD[q] + Noise.unit(Noise.hash(seed + 211, q, 0)) * 40;
            if (score < bestScore) { bestScore = score; best = q; }
        }
        if (best < 0) return;
        P[] site = fallPoint(best);
        P w = site[0], nrm = site[1];
        // Outward to the first sea column, then on past it so the channel opens into open water.
        double len = -1, first = -1;
        for (double s = 8; s <= 150; s += 4) {
            P p = w.sub(nrm.mul(s));
            // A bay of the outline in the way: the notch would pour into the basin a second time. No sea fall here.
            if (inside(p.x, p.z) > -4) return;
            // Past the low ridge that keeps the sea out of the basin elsewhere, or the notch would end in a wall.
            if (bio.water((int) p.x, (int) p.z) == 2) { first = s; len = Math.max(s + 18, outerBand + 16); break; }
        }
        if (len < 0) return;
        // From the first sea column to its end the notch runs through open water only, never back onto land.
        for (double s = first; s <= len; s += 4) {
            P p = w.sub(nrm.mul(s));
            if (bio.water((int) p.x, (int) p.z) != 2 || inside(p.x, p.z) > -4) return;
        }
        P end = w.sub(nrm.mul(len));
        if (regionEdge(end.x, end.z) < REGION_PAD + 30 || Math.hypot(end.x - basin.x(), end.z - basin.z()) > MAX_EXTENT - 40) return;
        if (placeWideFall(inside, bio, best)) return;
        double half = 7 + Noise.unit(Noise.hash(seed + 213, best, 1)) * 4;
        seaFall = new Fall(w.x, w.z, nrm.x, nrm.z, half, true);
        seaLen = len;
        falls.add(seaFall);
        pools.add(new Pool(w.x + nrm.x * (half + 7), w.z + nrm.z * (half + 7), half + 7, 4));
    }

    /** The point on the outline nearest edge cell q and the unit normal there pointing into the basin. */
    private P[] fallPoint(int q) {
        P c = cellCenter(q), in = inland(c);
        P out = c.dist(in) > 1 ? c.sub(in).unit() : gradient(c).mul(-1);
        P w = edge(in, out);
        return new P[] {w, inward(w.sub(out.mul(4)))};
    }

    /**
     * A giant sea fall where open sea reaches a long stretch of rim: at the ordinary fall's spot or at up to two other
     * coast spots, as wide as the coast allows. Only basins that already have an ordinary sea fall are upgraded.
     */
    private boolean placeWideFall(boolean[] inside, Biomes bio, int first) {
        P tree = tree2();
        List<double[]> ranked = new ArrayList<>();
        for (int q : edgeCells(inside)) {
            if (seaD[q] > 64 || cellCenter(q).dist(tree) < 450) continue;
            ranked.add(new double[] {q == first ? -1 : seaD[q] + Noise.unit(Noise.hash(seed + 211, q, 0)) * 40, q});
        }
        ranked.sort(Comparator.comparingDouble(e -> e[0]));
        List<P[]> spots = new ArrayList<>();
        for (double[] e : ranked) {
            P[] spot = fallPoint((int) e[1]);
            if (spots.stream().anyMatch(o -> o[0].dist(spot[0]) < 120)) continue;
            spots.add(spot);
            if (spots.size() == 3) break;
        }
        for (double half : WIDE_HALVES)
            for (P[] spot : spots) {
                P w = spot[0], n = spot[1], t = new P(-n.z, n.x);
                double len = wideLength(bio, w, n, half);
                if (len < 0) continue;
                seaFall = new Fall(w.x, w.z, n.x, n.z, half, true);
                seaLen = len;
                falls.add(seaFall);
                pools.add(new Pool(w.x + n.x * 12, w.z + n.z * 12, 16, 4));
                for (double s = -half + 6; s <= half - 6; s += 8) {
                    double a = lip(w, n, s);
                    if (!Double.isNaN(a)) seaPools.add(new Pool(w.x + t.x * s - n.x * (a - 9), w.z + t.z * s - n.z * (a - 9), 13, 4));
                }
                long h = Noise.hash(seed + 219, (int) w.x, (int) w.z);
                int rocks = 1 + (int) (h & 1);
                for (int k = 0; k < rocks; k++) {
                    double at = (rocks == 1 ? (Noise.unit(h >>> 1) - .5) * .6 : (k == 0 ? -1 : 1) * (.25 + .25 * Noise.unit(Noise.hash(h, k, 0)))) * half;
                    seaRocks.add(new double[] {at, 2 + 2 * Noise.unit(Noise.hash(h, k, 1))});
                }
                return true;
            }
        return false;
    }

    /** How far outward of w (negative: inland) the outline runs at offset s along the lip, or NaN past LIP_CURVE. */
    private double lip(P w, P n, double s) {
        P t = new P(-n.z, n.x), base = w.add(t.mul(s));
        if (inside(base.x + n.x * LIP_CURVE, base.z + n.z * LIP_CURVE) <= 0) return Double.NaN;
        for (double a = LIP_CURVE; a >= -LIP_CURVE; a -= 2)
            if (inside(base.x + n.x * a, base.z + n.z * a) > 0) continue;
            else return -a;
        return Double.NaN;
    }

    /**
     * Channel length for a fall of the given half width at w, or -1: every line across the whole mouth must leave the
     * rim within LIP_CURVE of the fall point, meet open sea within 150 blocks, never come back into the basin, and stay
     * in sea from there to the common end of the channel.
     */
    private double wideLength(Biomes bio, P w, P n, double half) {
        P t = new P(-n.z, n.x);
        double reach = half * 1.12 + 4, len = outerBand + 16;
        List<double[]> lines = new ArrayList<>();
        for (double s = -reach; ; s = Math.min(reach, s + 4)) {
            double a = lip(w, n, s);
            if (Double.isNaN(a)) return -1;
            double first = Double.NaN;
            for (double d = Math.max(8, a + 8); d <= a + 150; d += 4) {
                P p = w.add(t.mul(s)).sub(n.mul(d));
                if (inside(p.x, p.z) > -4) return -1;
                if (bio.water((int) p.x, (int) p.z) == 2) { first = d; break; }
            }
            if (Double.isNaN(first)) return -1;
            lines.add(new double[] {s, first});
            len = Math.max(len, first + 18);
            if (s >= reach) break;
        }
        for (double[] line : lines) {
            for (double d = line[1]; d <= len; d += 4) {
                P p = w.add(t.mul(line[0])).sub(n.mul(d));
                if (bio.water((int) p.x, (int) p.z) != 2 || inside(p.x, p.z) > -4) return -1;
            }
            P end = w.add(t.mul(line[0])).sub(n.mul(len));
            if (regionEdge(end.x, end.z) < REGION_PAD + 30 || Math.hypot(end.x - basin.x(), end.z - basin.z()) > MAX_EXTENT - 40) return -1;
        }
        return len;
    }

    // ---------------------------------------------------------------- fallen logs

    /** Logs along the creek banks in some basins, and one fallen Yggdrasil limb near the trunk in some others. */
    List<Log> logs() {
        List<Log> l = logs;
        if (l == null) synchronized (this) {
            if ((l = logs) == null) logs = l = buildLogs();
        }
        return l;
    }

    private List<Log> buildLogs() {
        List<Log> out = new ArrayList<>();
        long h = Noise.hash(seed + 221, basin.gridX(), basin.gridZ());
        if (Noise.unit(h) < .65) {
            int k = 0;
            for (Polyline c : creeks) for (int i = 20; i < c.n - 20; i += 37) {
                long hi = Noise.hash(seed + 223, basin.gridX() * 131 + k++, basin.gridZ() * 977 + i);
                if (Noise.unit(hi) > .30) continue;
                double tx = c.x[i + 1] - c.x[i - 1], tz = c.z[i + 1] - c.z[i - 1], tl = Math.hypot(tx, tz);
                if (tl < 1e-6) continue;
                tx /= tl;
                tz /= tl;
                double side = (hi & 1) == 0 ? 1 : -1, off = c.w[i] + 9 + Noise.unit(Noise.mix(hi)) * 3;
                double px = c.x[i] - tz * off * side, pz = c.z[i] + tx * off * side;
                boolean alongX = Math.abs(tx) >= Math.abs(tz);
                int len = 5 + (int) (Noise.unit(Noise.mix(hi ^ 7)) * 5);
                int x = (int) Math.floor(px) - (alongX ? len / 2 : 0), z = (int) Math.floor(pz) - (alongX ? 0 : len / 2);
                Log log = new Log(x, z, len, alongX, 1, 1, (int) (Noise.unit(Noise.mix(hi ^ 11)) * 1000));
                if (logFits(log, 1)) out.add(log);
            }
        }
        if (Noise.unit(Noise.mix(h ^ 0x4C494D42L)) < .5) {
            TreeShape t = tree();
            for (int k = 0; k < 12; k++) {
                double a = Noise.unit(Noise.hash(seed + 227, basin.gridX(), basin.gridZ() * 31 + k)) * Math.PI * 2;
                double dist = t.groundReach + 22, cx = treeX + Math.cos(a) * dist, cz = treeZ + Math.sin(a) * dist;
                boolean alongX = Math.abs(Math.cos(a)) >= Math.abs(Math.sin(a));
                int len = 16 + (int) (Noise.unit(Noise.hash(seed + 229, basin.gridZ(), basin.gridX() * 31 + k)) * 8);
                int x = (int) Math.floor(cx) - (alongX ? 0 : 1), z = (int) Math.floor(cz) - (alongX ? 1 : 0);
                if (alongX && Math.cos(a) < 0) x -= len;
                if (!alongX && Math.sin(a) < 0) z -= len;
                Log limb = new Log(x, z, len, alongX, 2, 2, Log.LIMB);
                if (logFits(limb, 4)) { out.add(limb); break; }
            }
        }
        if (Noise.unit(Noise.mix(h ^ 0x42524447L)) < .45) {
            Log b = creekBridge();
            if (b != null && out.stream().noneMatch(o -> overlaps(o, b, 3))) out.add(b);
        }
        return out;
    }

    /**
     * A broken Yggdrasil limb fallen across a narrow stretch of creek, near a walkway but off it, so players can use it
     * as a shortcut. Three rows, the middle one two high: one step up from the bank, one more onto the top. Water keeps
     * running underneath. Null when no stretch of creek fits.
     */
    private Log creekBridge() {
        Log best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        Terrain.Column col = new Terrain.Column();
        int k = 0;
        for (Polyline c : creeks) for (int i = 12; i < c.n - 12; i += 6) {
            k++;
            double tx = c.x[i + 2] - c.x[i - 2], tz = c.z[i + 2] - c.z[i - 2], tl = Math.hypot(tx, tz);
            if (tl < 1e-6) continue;
            tx /= tl;
            tz /= tl;
            // Logs are axis-aligned: keep stretches where the creek runs within about 27 degrees of an axis.
            if (Math.min(Math.abs(tx), Math.abs(tz)) > .45) continue;
            boolean alongX = Math.abs(tz) > Math.abs(tx);
            double cx = c.x[i], cz = c.z[i];
            double walk = walkDistance(cx, cz);
            if (walk < 10 || walk > 40) continue;
            if (Math.hypot(cx - treeX, cz - treeZ) < TreeShape.TRUNK_R + 90 || waterfallDistance(cx, cz) < 30) continue;
            // Out from the creek axis to dry bank on both sides.
            int neg = span(cx, cz, alongX, -1), pos = span(cx, cz, alongX, 1);
            if (neg < 0 || pos < 0) continue;
            int start = (int) Math.floor(alongX ? cx : cz) - neg - 3, len = neg + pos + 7;
            if (len > 30) continue;
            int x = alongX ? start : (int) Math.floor(cx) - 1, z = alongX ? (int) Math.floor(cz) - 1 : start;
            int deck = bridgeDeck(x, z, len, alongX, col);
            if (deck == Integer.MIN_VALUE) continue;
            double score = walk + len * .5 + Noise.unit(Noise.hash(seed + 233, k, i)) * 8;
            if (score < bestScore) { bestScore = score; best = new Log(x, z, len, alongX, 3, 2, Log.BRIDGE, deck); }
        }
        return best;
    }

    private static boolean overlaps(Log a, Log b, int gap) {
        int ax1 = a.x() + (a.alongX() ? a.len() : a.rows()), az1 = a.z() + (a.alongX() ? a.rows() : a.len());
        int bx1 = b.x() + (b.alongX() ? b.len() : b.rows()), bz1 = b.z() + (b.alongX() ? b.rows() : b.len());
        return a.x() - gap < bx1 && b.x() - gap < ax1 && a.z() - gap < bz1 && b.z() - gap < az1;
    }

    /** Blocks from the creek axis to the first column 2 or more from water, or -1 past 12. */
    private int span(double cx, double cz, boolean alongX, int dir) {
        for (int s = 1; s <= 12; s++) {
            double x = alongX ? cx + dir * s : cx, z = alongX ? cz : cz + dir * s;
            if (waterEdge(x, z, null) >= 2) return s;
        }
        return -1;
    }

    /**
     * Bottom-layer Y of a bridge laid at (x,z), or Integer.MIN_VALUE when it does not fit: both ends rest on dry,
     * level floor; nothing between pokes up into the limb; no water at or above it; clear of walkways, decks and ramps.
     */
    private int bridgeDeck(int x, int z, int len, boolean alongX, Terrain.Column col) {
        Shape s = new Shape();
        int deck = Integer.MIN_VALUE, lo = Integer.MAX_VALUE;
        // Ends first: the three outer columns on each side carry the limb.
        for (int a = 0; a < len; a++) {
            boolean end = a < 3 || a >= len - 3;
            for (int r = 0; r < 3; r++) {
                int bx = alongX ? x + a : x + r, bz = alongX ? z + r : z + a;
                double px = bx + .5, pz = bz + .5;
                if (walkDistance(px, pz) < 4 || onRamp(px, pz, 6) || nearVillage(px, pz, 4)) return Integer.MIN_VALUE;
                shape(px, pz, s);
                if (s.u < band(px, pz, s.hw) + 6) return Integer.MIN_VALUE;
                Terrain.plan(this, bx, bz, 70, 63, col);
                if (col.deck != Terrain.NONE) return Integer.MIN_VALUE;
                if (end) {
                    if (col.water != Terrain.NONE || col.kind != Terrain.Kind.FLOOR) return Integer.MIN_VALUE;
                    deck = Math.max(deck, col.y + 1);
                    lo = Math.min(lo, col.y + 1);
                }
            }
        }
        if (deck - lo > 1) return Integer.MIN_VALUE;   // banks must be level within one block
        for (int a = 3; a < len - 3; a++) for (int r = 0; r < 3; r++) {
            int bx = alongX ? x + a : x + r, bz = alongX ? z + r : z + a;
            Terrain.plan(this, bx, bz, 70, 63, col);
            if (col.y >= deck || col.water != Terrain.NONE && col.water >= deck) return Integer.MIN_VALUE;
        }
        // The limb must actually span water, not just lie on a dip.
        int mid = len / 2;
        Terrain.plan(this, alongX ? x + mid : x + 1, alongX ? z + 1 : z + mid, 70, 63, col);
        return col.water == Terrain.NONE ? Integer.MIN_VALUE : deck;
    }

    /** Every column of the log lies on plain dry floor: off water, paths, fans, falls, the ring wall and the trunk clearing. */
    private boolean logFits(Log log, double clearance) {
        Shape s = new Shape();
        for (int i = 0; i < log.len(); i++) for (int r = 0; r < log.rows(); r++) {
            double x = (log.alongX() ? log.x() + i : log.x() + r) + .5, z = (log.alongX() ? log.z() + r : log.z() + i) + .5;
            shape(x, z, s);
            if (s.u < band(x, z, s.hw) + 12) return false;
            if (waterEdge(x, z, null) < 6 + clearance || walkDistance(x, z) < clearance + 3) return false;
            if (waterfallDistance(x, z) < 40 || onRamp(x, z, 8) || nearVillage(x, z, 4)) return false;
            if (Math.hypot(x - treeX, z - treeZ) < TreeShape.TRUNK_R + 90) return false;
            double floor = floorY(x, z);
            if (ringWall(x, z, floor) != Double.NEGATIVE_INFINITY) return false;
            if (fan(x, z, 63 + 27, floor) > floor + .5) return false;
        }
        return true;
    }

    /** Columns that should carry the basin biome. */
    boolean inBiome(double x, double z) {
        if (Math.hypot(x - basin.x(), z - basin.z()) > extent) return false;
        return inside(x, z) >= -6;
    }

    boolean touchesChunk(int x0, int z0) {
        return inZone(x0 + 8, z0 + 8, 34);
    }

    /** Whether a box on the XZ plane comes within margin blocks of the edited zone. */
    public boolean touches(int minX, int minZ, int maxX, int maxZ, int margin) {
        return touches(minX, minZ, maxX, maxZ, margin, false);
    }

    /** Whether a structure box comes within margin blocks of the zone structures must keep out of. */
    public boolean touchesStructureZone(int minX, int minZ, int maxX, int maxZ, int margin) {
        return touches(minX, minZ, maxX, maxZ, margin, true);
    }

    private boolean touches(int minX, int minZ, int maxX, int maxZ, int margin, boolean structures) {
        double nx = Noise.clamp(basin.x(), minX, maxX), nz = Noise.clamp(basin.z(), minZ, maxZ);
        if (Math.hypot(nx - basin.x(), nz - basin.z()) > extent + margin) return false;
        int step = 6;
        for (int x = minX; ; x = Math.min(maxX, x + step)) {
            for (int z = minZ; ; z = Math.min(maxZ, z + step)) {
                if (structures ? structureZone(x, z, margin + step) : inZone(x, z, margin + step)) return true;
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

    // ---------------------------------------------------------------- read-only view for QA tools

    public boolean inZone(double x, double z) {
        return inZone(x, z, 0);
    }

    /** Water the layout places on purpose: creeks, pools and waterfalls. Anything else in the zone is a leak. */
    public boolean expectsWater(int x, int y, int z, int sea) {
        int fall = Terrain.waterfall(this, x, z), spring = Terrain.springY(this, x, z, sea);
        if (fall == 1 && y == spring || fall == 2 && y <= spring) return true;
        if (y <= sea - 1 && y >= sea - 4 && inside(x + .5, z + .5) < 2 && seaChannel(x + .5, z + .5) < seaHalf()) return true;
        VillageSite v = village();
        return y <= waterY && y >= waterY - 4
            && (waterEdge(x + .5, z + .5, null) < .5 || v != null && v.portEdge(x + .5, z + .5) < .5);
    }

    /** Evenly spaced creek centre points over all creeks as {x, z}. */
    public List<double[]> creekSamples(int count) {
        List<double[]> out = new ArrayList<>();
        int total = 0;
        for (Polyline c : creeks) total += c.n;
        if (total == 0) return out;
        for (int i = 0; i < count; i++) {
            int k = (int) Math.round((double) i * (total - 1) / Math.max(1, count - 1));
            for (Polyline c : creeks) {
                if (k < c.n) { out.add(new double[] {c.x[k], c.z[k]}); break; }
                k -= c.n;
            }
        }
        return out;
    }

    /** All waterfalls as {x, z, nx, nz}. */
    public List<double[]> waterfallPoints() {
        List<double[]> out = new ArrayList<>();
        for (Fall f : falls) out.add(new double[] {f.x, f.z, f.nx, f.nz, f.half, f.sea ? 1 : 0});
        return out;
    }

    /** Spring height of the waterfall at a column: sea surface for the sea fall, cliff spring otherwise. */
    public int springY(int x, int z, int sea) {
        return Terrain.springY(this, x, z, sea);
    }

    /** Planned ridge crest just outside the rim at (x,z) for a vanilla top of topY, for the in-game check. */
    public int plannedRim(int x, int z, int topY, int sea) {
        return topY + (int) Math.round(bermLift(x + .5, z + .5, 0, topY, sea));
    }

    /** 1 = spring column, 2 = falling sheet column, 0 = neither (see Terrain.waterfall). */
    public int waterfallKind(int x, int z) {
        return Terrain.waterfall(this, x, z);
    }

    public boolean hasSeaFall() {
        return seaFall != null;
    }

    public int logCount() {
        return logs().size();
    }

    /** Mossy boulders beside the roots where they spread over the floor, in about half the basins. */
    List<Boulder> boulders() {
        List<Boulder> b = boulders;
        if (b == null) synchronized (this) {
            if ((b = boulders) == null) boulders = b = buildBoulders();
        }
        return b;
    }

    private List<Boulder> buildBoulders() {
        List<Boulder> out = new ArrayList<>();
        if (Noise.unit(Noise.hash(seed + 241, basin.gridX(), basin.gridZ())) >= .5) return out;
        TreeShape t = tree();
        int k = 0;
        for (TreeShape.Root root : t.roots) {
            long h = Noise.hash(seed + 243, basin.gridX() * 131 + k, basin.gridZ() * 977 + k++);
            if (Noise.unit(h) >= .3) continue;
            double ux = Math.cos(root.angle()), uz = Math.sin(root.angle());
            double side = (h & 1) == 0 ? 1 : -1, off = 4 + Noise.unit(Noise.mix(h)) * 4, out2 = 2 + Noise.unit(Noise.mix(h ^ 3)) * 6;
            double cx = root.footX() + ux * out2 - uz * off * side, cz = root.footZ() + uz * out2 + ux * off * side;
            double r = 2 + Noise.unit(Noise.mix(h ^ 5)) * 1.5;
            int y = boulderFloor(cx, cz, r);
            if (y == Integer.MIN_VALUE) continue;
            Boulder nb = new Boulder((int) Math.floor(cx), y, (int) Math.floor(cz), r);
            if (out.stream().anyMatch(o -> Math.hypot(o.x() - nb.x(), o.z() - nb.z()) < o.r() + nb.r() + 3)) continue;
            out.add(nb);
        }
        return out;
    }

    /**
     * Planned ground height under a boulder at (cx,cz), or Integer.MIN_VALUE when it does not fit: plain dry floor
     * within two blocks of level, clear of paths, water, ramps, fans and logs.
     */
    private int boulderFloor(double cx, double cz, double r) {
        Shape s = new Shape();
        Terrain.Column col = new Terrain.Column();
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (double dx = -r - 1; dx <= r + 1; dx += 1) for (double dz = -r - 1; dz <= r + 1; dz += 1) {
            if (dx * dx + dz * dz > (r + 1) * (r + 1)) continue;
            double x = cx + dx, z = cz + dz;
            shape(x, z, s);
            if (s.u < band(x, z, s.hw) + 8) return Integer.MIN_VALUE;
            if (walkDistance(x, z) < 3 || waterEdge(x, z, null) < 3 || onRamp(x, z, 4) || waterfallDistance(x, z) < 20) return Integer.MIN_VALUE;
            double floor = floorY(x, z);
            if (fan(x, z, 63 + 27, floor) > floor + .5 || ringWall(x, z, floor) != Double.NEGATIVE_INFINITY) return Integer.MIN_VALUE;
            if (nearLog(x, z, 2) || nearVillage(x, z, 2)) return Integer.MIN_VALUE;
            Terrain.plan(this, (int) Math.floor(x), (int) Math.floor(z), 70, 63, col);
            if (col.kind != Terrain.Kind.FLOOR || col.water != Terrain.NONE || col.path) return Integer.MIN_VALUE;
            lo = Math.min(lo, col.y);
            hi = Math.max(hi, col.y);
        }
        return hi - lo > 2 ? Integer.MIN_VALUE : lo;
    }

    /** Whether (x,z) lies within margin blocks of a root boulder; small trees keep off them. */
    boolean nearBoulder(double x, double z, double margin) {
        for (Boulder b : boulders()) if (Math.hypot(x - b.x() - .5, z - b.z() - .5) < b.r() + margin) return true;
        return false;
    }

    private static volatile boolean villages = true;
    private boolean villageSearching;

    /** Called when the Overworld loads: whether the world generates structures. Clears cache if toggled. */
    public static void useVillages(boolean on) {
        if (villages != on) {
            villages = on;
            CACHE.clear();
        }
    }

    /**
     * The basin's village site, or null. Searched once, only in the basins the seed rolled and only in worlds that
     * generate structures, so the pad, the paths, the dock and /yggdrasil locate all agree with the game. While the
     * search runs it plans terrain heights along candidate paths, and the basin then reads as one without a village.
     */
    public VillageSite village() {
        if (!villageRoll || !villages) return null;
        if (!villageSearched) synchronized (this) {
            if (villageSearching) return null;
            if (!villageSearched) {
                villageSearching = true;
                try {
                    village = VillageSite.search(this);
                } finally {
                    villageSearching = false;
                }
                villageSearched = true;
            }
        }
        return village;
    }

    private volatile Optional<OldLandingPlan.Result> abandoned;

    /** The abandoned landing of a basin without a town (0.9.4 rules, structures on), or null. Planned once. */
    OldLandingPlan.Result abandoned() {
        Optional<OldLandingPlan.Result> a = abandoned;
        if (a == null) synchronized (this) {
            if ((a = abandoned) == null)
                abandoned = a = Optional.ofNullable(!villages || village() != null || !VillageSite.rollsRuin(worldSeed, basin, rules)
                    ? null : OldLandingPlan.abandoned(this));
        }
        return a.orElse(null);
    }

    /** Whether (x,z) is on the village pad, blend ring, paths or harbour, or within margin blocks of them. */
    boolean nearVillage(double x, double z, double margin) {
        VillageSite v = village();
        return v != null && (v.covers(x, z, margin) || v.pathDistance(x, z) < margin + 1.5 || v.nearHarbour(x, z, margin));
    }

    boolean nearLog(double x, double z, double margin) {
        for (Log l : logs()) {
            double x1 = l.x() + (l.alongX() ? l.len() : l.rows()), z1 = l.z() + (l.alongX() ? l.rows() : l.len());
            if (x > l.x() - margin && x < x1 + margin && z > l.z() - margin && z < z1 + margin) return true;
        }
        return false;
    }

    /** Whether (x,z) is within margin blocks of the old landing under the roots, its signs or its lectern. */
    boolean nearLanding(double x, double z, double margin) {
        VillageSite v = village();
        OldLandingPlan.Result river = v != null ? v.landing(this) : abandoned();
        if (river == null) return false;
        var landing = river.landing();
        if (landing != null && Math.hypot(x - landing.x(), z - landing.z()) < margin + 14) return true;
        var lectern = river.lectern();
        if (lectern != null && Math.hypot(x - lectern.x(), z - lectern.z()) < margin) return true;
        for (var sign : river.signs())
            if (Math.hypot(x - sign.bank().x(), z - sign.bank().z()) < margin) return true;
        return false;
    }

    /** Whether (x,z) lies within margin blocks of the limb across the creek; small trees keep off it. */
    boolean nearBridge(double x, double z, double margin) {
        for (Log l : logs()) {
            if (l.wood() != Log.BRIDGE) continue;
            double x1 = l.x() + (l.alongX() ? l.len() : l.rows()), z1 = l.z() + (l.alongX() ? l.rows() : l.len());
            if (x > l.x() - margin && x < x1 + margin && z > l.z() - margin && z < z1 + margin) return true;
        }
        return false;
    }

    /** Middle of the broken limb across a creek, as {x, z}, or null when this basin has none. */
    public int[] bridgeAt() {
        for (Log l : logs())
            if (l.wood() == Log.BRIDGE)
                return l.alongX() ? new int[] {l.x() + l.len() / 2, l.z() + 1} : new int[] {l.x() + 1, l.z() + l.len() / 2};
        return null;
    }

    /** First waterfall, {x, z, nx, nz}. */
    public double[] waterfallPoint() {
        return waterfallPoints().get(0);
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

    public int areaCells() {
        return cells;
    }

    public String typeName() {
        String c = switch (center) {
            case MEADOW -> "open meadow";
            case LAKE -> "island lake";
            case TERRACE -> "terraced bowl";
            case CENOTE -> "walled sinkhole pool";
            case HORSESHOE -> "horseshoe falls";
            case GORGE -> "root-bridge gorge";
        };
        return (type == Archetype.LOBED ? "lobed" : type == Archetype.WINDING ? "winding" : "patchwork") + " basin, " + c + ", " + (style == CliffStyle.STONE ? "grey cliffs" : "red cliffs") + (openMeadow ? ", sparse trees" : "") + (seaFall != null ? ", sea waterfall" : "");
    }

    // ---------------------------------------------------------------- builders

    private P tree2() {
        return new P(treeX, treeZ);
    }

    /** Climbs from an edge cell to clearly inside ground, for the edge search to start from. */
    private P inland(P c) {
        P p = c;
        for (int i = 0; i < 60 && inside(p.x, p.z) < 10; i++) {
            P best = p;
            double bu = inside(p.x, p.z);
            for (int k = 0; k < 8; k++) {
                P q = p.add(P.dir(k * Math.PI / 4).mul(4));
                double u = inside(q.x, q.z);
                if (u > bu) { bu = u; best = q; }
            }
            if (best == p) break;
            p = best;
        }
        return p;
    }

    /** Walks from an interior point along dir until the outline. */
    private P edge(P from, P dir) {
        double step = 2;
        P p = from;
        if (inside(p.x, p.z) <= 0) return p;
        for (int i = 0; i < 1200 && inside(p.x, p.z) > 0; i++) p = p.add(dir.mul(step));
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

    private void creek(List<P> control, Random r, boolean addPond, double pondR) {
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
        for (int iter = 0; iter < 80; iter++) {
            boolean moved = false;
            for (int i = 1; i < pts.size() - 1; i++) {
                P p = pts.get(i);
                if (p.dist(plunge) <= 22) continue;
                Shape s = new Shape();
                shape(p.x, p.z, s);
                double need = 3.4 + 5 + 2;
                if (s.u < need) { pts.set(i, p.add(inward(p).mul(Math.min(4, need - s.u + .5)))); moved = true; }
            }
            if (!moved) break;
        }
        pts = resample(pts, 3);
        // Anything still near or past the edge climbs the coarse distance field (no small-scale wiggle), but only
        // while that gains ground, so points in a narrow arm stop on its centre line instead of piling up.
        for (int i = 1; i < pts.size() - 1; i++) {
            P p = pts.get(i);
            if (p.dist(plunge) <= 8) continue;
            double coarse = bilinear(sd, p.x, p.z, -1e4);
            for (int k = 0; k < 120 && inside(p.x, p.z) < 11; k++) {
                P q = p.add(gradient(p).mul(2));
                double cq = bilinear(sd, q.x, q.z, -1e4);
                if (cq <= coarse) break;   // top of a narrow arm: stay on its centre line
                p = q;
                coarse = cq;
            }
            pts.set(i, p);
        }
        pts = resample(pts, 3);
        double[] widths = new double[pts.size()];
        double total = 3 * (pts.size() - 1);
        long ws = seed + 61 + creeks.size() * 7919L;
        for (int i = 0; i < widths.length; i++) {
            double s = 3 * i;
            widths[i] = 2.1 + .5 * (1 + Noise.fbm(ws, s, 0, 60, 2)) + .5 * Noise.smooth((s - total + 25) / 25);
        }
        creeks.add(new Polyline(pts, widths, 24));
        if (addPond) {
            P end = pts.get(pts.size() - 1);
            pools.add(new Pool(end.x, end.z, pondR, 2));
        }
    }

    private void walkway(List<P> control, Random r) {
        List<P> ctl = new ArrayList<>(control);
        P last = ctl.get(ctl.size() - 1), tree = tree2();
        P approach = last.sub(tree).unit();
        ctl.add(tree.add(approach.mul(TreeShape.TRUNK_R + 2)));
        List<P> pts = spline(ctl, 3);
        meander(pts, rr(r, 2, 4), rr(r, 35, 55), r.nextDouble() * 6.283);
        pts = resample(pts, 2);
        double[] w = new double[pts.size()];
        Arrays.fill(w, 1.7);
        walkways.add(new Polyline(pts, w, 32));   // open meadows keep trees 28 blocks off the path
        approaches.add(approach.angle());
    }

    private void chooseView() {
        P tree = tree2(), best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        List<P> candidates = new ArrayList<>();
        for (Polyline w : walkways) for (int i = 0; i < w.n; i += 3) candidates.add(new P(w.x[i], w.z[i]));
        for (int rad = 220; rad <= 400; rad += 20)
            for (int a = 0; a < 360; a += 6) candidates.add(tree.add(P.dir(Math.toRadians(a)).mul(rad)));
        for (P c : candidates) {
            Shape s = new Shape();
            shape(c.x, c.z, s);
            if (s.u < band(c.x, c.z, s.hw) + 12) continue;
            if (waterEdge(c.x, c.z, null) < 8 || fan(c.x, c.z, 140, floorY(c.x, c.z)) > floorY(c.x, c.z) - 1) continue;
            double d = c.dist(tree);
            double score = -Math.abs(d - 320) + (walkDistance(c.x, c.z) < 3 ? 40 : 0);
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

    private double measureExtent(boolean[] inside) {
        double e = 0;
        for (int q = 0; q < inside.length; q++) if (inside[q]) {
            P c = cellCenter(q);
            e = Math.max(e, Math.hypot(c.x - basin.x(), c.z - basin.z()));
        }
        e += G + edgeAmp + Math.max(outerBand, BERM_REACH) + 10;
        if (seaFall != null) e = Math.max(e, Math.hypot(seaFall.x() - seaFall.nx() * seaLen - basin.x(), seaFall.z() - seaFall.nz() * seaLen - basin.z()) + 20);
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

    /** Distance outside a widened polyline (negative inside), or +infinity beyond its reach. */
    static double edge(Polyline line, double x, double z) {
        double[] w = new double[1];
        double d = line.distance(x, z, w);
        return d == Double.POSITIVE_INFINITY ? d : d - w[0];
    }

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
