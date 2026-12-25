package forest.yggdrasil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The shape of one fallen Yggdrasil branch: a hollow tube lying on the ground, thick at the broken mouth and thin at
 * the far end, with side arms and leaf crowns. Pure Java, so the same inputs give the same blocks on every loader and
 * game version and the offline checks can walk it. Instances are immutable after construction.
 */
final class BranchShape {
    enum Variant { TEMPERATE, SNOWY, ARID, LUSH, COASTAL, BASIN }

    enum Kind { BARK, STRIPPED, AIR, PLANKS, LEAF, LIGHT, DOOR_LOWER, DOOR_UPPER, BED_FOOT, BED_HEAD, STOVE, BARREL, TABLE, CHIMNEY, CHEST }

    /** What grows or settles on a block of the finished branch; decided per block, applied only where the world has air. */
    enum Dressing { NONE, MOSS, SNOW, SAND, MUSHROOM, VINE, ICICLE, LICHEN }

    /** One block of the plan. (faceX, faceZ) is the direction a door, bed, stove or chest faces; zero otherwise. */
    record Cell(Kind kind, int faceX, int faceZ) {}

    /** Ground samples taken along the axis. */
    static final int SAMPLES = 9;
    /** Ground samples taken on the way out of the mouth, one per block. */
    static final int FRONT = 5;
    /** All ground samples of a branch: along the axis, then out of the mouth. */
    static final int POINTS = SAMPLES + FRONT;
    /** Ground that rises or falls more than this under the branch is rejected. */
    static final int MAX_RELIEF = 7;
    /** A trunk that has to come down to let people in may sink this share of its radius into higher ground behind the mouth. */
    private static final double SUNK = .4;
    /** The thin end of such a trunk hangs at most this many blocks above the ground. */
    private static final int HANG = 5;
    /** Shell thickness: an outer layer of bark and an inner layer of stripped wood. */
    private static final double WALL = 2.0;
    /** No block lies farther than this from the centre along either axis. */
    static final int REACH = 48;

    /** Where a branch lies, before the ground is known. */
    record Frame(long seed, int centreX, int centreZ, double dx, double dz, int length, double bow, double r0,
            boolean inhabited) {
        /** Station i runs from the broken mouth (0) to the thin tip (length). */
        double px(double i) {
            return centreX + .5 + dx * (i - length / 2) - dz * bow * Math.sin(Math.PI * i / length);
        }

        double pz(double i) {
            return centreZ + .5 + dz * (i - length / 2) + dx * bow * Math.sin(Math.PI * i / length);
        }

        int sampleX(int k) {
            return k < SAMPLES ? (int) Math.floor(px(k * length / (double) (SAMPLES - 1))) : wayX(k - SAMPLES);
        }

        int sampleZ(int k) {
            return k < SAMPLES ? (int) Math.floor(pz(k * length / (double) (SAMPLES - 1))) : wayZ(k - SAMPLES);
        }

        /**
         * Block k of the straight way through the mouth: 0 is the first one outside, higher ones lead away, negative
         * ones lie in the passage. Each shares a side with the next, so level ground along it can be walked.
         */
        int wayX(int k) { return (int) Math.floor(px(0)) - (int) Math.signum(dx) * alongX(k + firstOutside()); }

        int wayZ(int k) {
            int steps = k + firstOutside();
            return (int) Math.floor(pz(0)) - (int) Math.signum(dz) * (steps - alongX(steps));
        }

        /** How many of this many steps out of the mouth go along x; the others go along z. */
        private int alongX(int steps) { return (int) Math.floor(steps * Math.abs(dx) / (Math.abs(dx) + Math.abs(dz)) + .5); }

        /** Steps from the block of station 0 to the first one whose middle lies in front of the flat cut. */
        private int firstOutside() {
            int k = 3;
            while (ahead(k - 1) > 0) k--;
            return k;
        }

        private double ahead(int steps) {
            double x = Math.floor(px(0)) - Math.signum(dx) * alongX(steps) + .5 - px(0);
            double z = Math.floor(pz(0)) - Math.signum(dz) * (steps - alongX(steps)) + .5 - pz(0);
            return -(x * dx + z * dz);
        }
    }

    /**
     * yaw is the direction the thin tip points, in radians. A branch with a keeper lies due north, south, east or west
     * and straight: plank walls and doors only close on the block grid.
     */
    static Frame frame(long seed, int centreX, int centreZ, double yaw, boolean inhabited) {
        double length = 44 + (int) (roll(seed, 1) * (inhabited ? 19 : 27));
        double dx = Math.cos(yaw), dz = Math.sin(yaw), bow = (roll(seed, 3) - .5) * 10;
        if (inhabited) {
            double snapped = Math.round(yaw / (Math.PI / 2)) * (Math.PI / 2);
            dx = Math.rint(Math.cos(snapped));
            dz = Math.rint(Math.sin(snapped));
            bow = 0;
        }
        double r0 = (inhabited ? 6.2 : 5.0) + roll(seed, 2) * .7;
        return new Frame(seed, centreX, centreZ, dx, dz, (int) length, bow, r0, inhabited);
    }

    /** How much the ground under the branch rises and falls. */
    static int relief(int[] ground) {
        int lo = ground[0], hi = ground[0];
        for (int k = 1; k < SAMPLES; k++) {
            lo = Math.min(lo, ground[k]);
            hi = Math.max(hi, ground[k]);
        }
        return hi - lo;
    }

    /**
     * Lays a branch on the ground, or returns null where nobody could walk into it: the ground in front of the mouth is
     * too steep, or the trunk would have to vanish under a rise to bring the mouth down to it.
     */
    static BranchShape lay(Frame frame, Variant variant, int[] ground) {
        for (int k = SAMPLES + 1; k < POINTS; k++) if (Math.abs(ground[k] - ground[k - 1]) > 1) return null;
        var branch = new BranchShape(frame, variant, ground);
        return branch.rests && branch.opens(ground) ? branch : null;
    }

    final Frame frame;
    final Variant variant;
    /** Walking level per station: flat in the keeper's room, at most one block up or down per step elsewhere. */
    private final int[] floor;
    private final double[] axisY;
    /** False where the trunk cannot come to rest with its mouth on the ground. */
    private final boolean rests;
    /** Stations 0..hollow can be walked into. The keeper's room lies between the two walls. */
    final int hollow, wallA, wallB;
    /** Where the keeper stands; only meaningful when inhabited. */
    final int keeperX, keeperY, keeperZ;
    final Map<Long, Cell> blocks = new HashMap<>();
    private final Map<Long, List<Long>> byChunk = new HashMap<>();
    int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE,
        minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;

    /** ground holds the top solid block at each of the frame's sample points; lay also tells whether the branch fits there. */
    BranchShape(Frame frame, Variant variant, int[] ground) {
        this.frame = frame;
        this.variant = variant;
        int n = frame.length();
        double[] g = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = i * (SAMPLES - 1) / (double) n;
            int k = Math.min(SAMPLES - 2, (int) t);
            g[i] = ground[k] + (ground[k + 1] - ground[k]) * (t - k);
        }
        // Rest on the ground: a straight chord fitted to the ground under both ends, lifted where it would be swallowed.
        double a = average(g, 0, n / 4), b = average(g, n - n / 4, n), lift = 0;
        axisY = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            axisY[i] = a + (b - a) * i / n + 1 + radius(i) * sink();
            lift = Math.max(lift, g[i] + 1 - (axisY[i] + radius(i) * .15));
        }
        for (int i = 0; i <= n; i++) axisY[i] += Math.max(0, lift);
        boolean inhabited = frame.inhabited();
        hollow = (int) (n * (inhabited ? .5 : .42));
        wallA = inhabited ? 7 : -1;
        wallB = inhabited ? 18 : -1;
        int[] f = levels(n);
        // The mouth has to be within a step of the ground in front of it. Where it is not, that end comes to rest there,
        // the trunk leans on whatever rises highest behind it, and the thin end hangs free if it has to.
        int step = f[0] - ground[SAMPLES];
        boolean rests = true;
        if (Math.abs(step) > 1) {
            double mouth = axisY[0] - radius(0) * sink() - step + Integer.signum(step), tip = b + 1;
            for (int i = 1; i <= n; i++)
                tip = Math.max(tip, mouth + (g[i] + 1 - radius(i) * (sink() + SUNK) - mouth) * n / i);
            rests = tip <= b + 1 + HANG;
            for (int i = 0; i <= n; i++) axisY[i] = mouth + (tip - mouth) * i / n + radius(i) * sink();
            f = levels(n);
        }
        this.rests = rests;
        floor = f;
        trunk(n);
        int arms = 3 + (int) (roll(frame.seed(), 4) * 3);
        for (int i = 0; i < arms; i++) arm((.40 + .52 * (i + roll(frame.seed(), 10 + i) * .7) / arms) * n, i);
        crown(frame.px(n), axisY[n] + 1, frame.pz(n), 2.6 + roll(frame.seed(), 5), Noise.hash(frame.seed(), 401, 0));
        if (inhabited) room();
        if (variant == Variant.BASIN) lights();
        int mid = inhabited ? (wallA + wallB) / 2 : 0;
        keeperX = (int) Math.floor(frame.px(mid));
        keeperY = floor[mid] + 1;
        keeperZ = (int) Math.floor(frame.pz(mid));
        for (long key : blocks.keySet()) {
            int x = keyX(key), y = keyY(key), z = keyZ(key);
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            byChunk.computeIfAbsent(chunkKey(x >> 4, z >> 4), c -> new ArrayList<>()).add(key);
        }
    }

    /** The plan's blocks inside one chunk. */
    List<Long> inChunk(int chunkX, int chunkZ) {
        return byChunk.getOrDefault(chunkKey(chunkX, chunkZ), List.of());
    }

    private static long chunkKey(int cx, int cz) { return ((long) cx << 32) | (cz & 0xFFFFFFFFL); }

    static long key(int x, int y, int z) {
        return ((x + 33554432L) << 38) | ((z + 33554432L) << 12) | (y + 2048);
    }

    static int keyX(long k) { return (int) (k >>> 38) - 33554432; }
    static int keyZ(long k) { return (int) ((k >>> 12) & 0x3FFFFFF) - 33554432; }
    static int keyY(long k) { return (int) (k & 0xFFF) - 2048; }

    Cell at(int x, int y, int z) { return blocks.get(key(x, y, z)); }

    int floorY(int station) { return floor[Math.max(0, Math.min(station, floor.length - 1))]; }

    double radius(double i) {
        return frame.r0() + (1.7 - frame.r0()) * Math.pow(i / frame.length(), 1.15);
    }

    /** Share of the radius that stands above the ground line. */
    private double sink() {
        return switch (variant) { case ARID -> .15; case COASTAL -> .3; default -> .45; };
    }

    private void put(int x, int y, int z, Kind kind) { put(x, y, z, kind, 0, 0); }

    private void put(int x, int y, int z, Kind kind, int faceX, int faceZ) {
        blocks.put(key(x, y, z), new Cell(kind, faceX, faceZ));
    }

    private Kind kind(int x, int y, int z) {
        Cell c = at(x, y, z);
        return c == null ? null : c.kind();
    }

    private static double roll(long seed, int salt) { return Noise.unit(Noise.hash(seed, salt, 0x42524E43)); }

    private static double average(double[] g, int a, int b) {
        double s = 0;
        for (int i = a; i <= b; i++) s += g[i];
        return s / (b - a + 1);
    }

    private int[] levels(int n) {
        int[] f = new int[n + 1];
        for (int i = 0; i <= n; i++) f[i] = (int) Math.floor(axisY[i] - (radius(i) - WALL) * .62);
        boolean inhabited = frame.inhabited();
        if (inhabited) {
            int m = f[(wallA + wallB) / 2];
            for (int i = wallA - 1; i <= wallB + 1; i++) f[i] = m;
        }
        int from = inhabited ? wallB + 1 : 0, back = inhabited ? wallA - 1 : 0;
        for (int i = from + 1; i <= n; i++) f[i] = Math.max(f[i - 1] - 1, Math.min(f[i - 1] + 1, f[i]));
        for (int i = back - 1; i >= 0; i--) f[i] = Math.max(f[i + 1] - 1, Math.min(f[i + 1] + 1, f[i]));
        return f;
    }

    /** Whether a player can walk through the mouth both ways: every block of the way is at most one step from the last. */
    private boolean opens(int[] ground) {
        int last = ground[SAMPLES];
        for (int k = -1; k >= -4; k--) {
            int x = frame.wayX(k), z = frame.wayZ(k), y = last + 1;
            while (y >= last - 1 && !stands(x, y, z)) y--;
            if (y < last - 1) return false;
            last = y;
        }
        return true;
    }

    /** Whether (x,y,z) is floor with room for a player above it. */
    private boolean stands(int x, int y, int z) {
        Kind under = kind(x, y, z);
        return under != null && under != Kind.AIR && kind(x, y + 1, z) == Kind.AIR && kind(x, y + 2, z) == Kind.AIR;
    }

    private void trunk(int n) {
        int reach = (int) Math.ceil(frame.r0()) + 1;
        // Sun-bleached wood where the ground is dry: no bark left.
        Kind outer = variant == Variant.ARID ? Kind.STRIPPED : Kind.BARK;
        double x0 = Math.min(frame.px(0), frame.px(n)) - 12, x1 = Math.max(frame.px(0), frame.px(n)) + 12;
        double z0 = Math.min(frame.pz(0), frame.pz(n)) - 12, z1 = Math.max(frame.pz(0), frame.pz(n)) + 12;
        double[] ax = new double[n + 1], az = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            ax[i] = frame.px(i);
            az[i] = frame.pz(i);
        }
        long seed = frame.seed();
        // Nearest axis station per column, then a true distance test against that station: round, no gaps on the bend.
        for (int cx = (int) Math.floor(x0); cx <= x1; cx++)
            for (int cz = (int) Math.floor(z0); cz <= z1; cz++) {
                double best = Double.MAX_VALUE;
                int bi = 0;
                for (int i = 0; i <= n; i++) {
                    double ex = ax[i] - cx - .5, ez = az[i] - cz - .5, d = ex * ex + ez * ez;
                    if (d < best) {
                        best = d;
                        bi = i;
                    }
                }
                double side = Math.sqrt(best), rad = radius(bi);
                // Flat cut: an open mouth, not a rounded cap.
                if (side > rad || (cx + .5 - ax[0]) * frame.dx() + (cz + .5 - az[0]) * frame.dz() < 0) continue;
                for (int y = (int) Math.floor(axisY[bi]) - reach; y <= axisY[bi] + reach; y++) {
                    double d = Math.hypot(side, y + .5 - axisY[bi]);
                    if (d > rad + .35 * (Noise.unit(Noise.hash(seed, cx >> 1, y >> 1, cz >> 1)) - .5)) continue;
                    double in = rad - WALL;
                    boolean inside = bi <= hollow && in > 1.6 && d < in;
                    // The broken end is jagged; only the shell breaks off, the passage is always carved.
                    if (!inside && bi < 3 && Noise.unit(Noise.hash(seed + 5, cx, y, cz)) < .45 - bi * .15) continue;
                    if (inside) {
                        int f = floor[bi];
                        put(cx, y, cz, y < f ? outer
                            : y == f ? (bi > wallA && bi < wallB ? Kind.PLANKS : Kind.STRIPPED) : Kind.AIR);
                    } else {
                        put(cx, y, cz, bi <= hollow && in > 1.6 && d < in + .85 && y > floor[bi] ? Kind.STRIPPED : outer);
                    }
                }
            }
    }

    private void arm(double at, int i) {
        long seed = frame.seed();
        double side = (i & 1) == 0 ? 1 : -1;
        double yaw = Math.atan2(frame.dz(), frame.dx()) + side * (.6 + roll(seed, 20 + i) * .6);
        double up = .25 + roll(seed, 30 + i) * .75, len = 7 + (int) (roll(seed, 40 + i) * 8);
        double ra = Math.min(1.9, radius(at) * .55), flat = Math.cos(up) * len;
        int s = (int) at;
        double ax = frame.px(at), ay = axisY[s] + radius(at) * .3, az = frame.pz(at);
        double bx = ax + Math.cos(yaw) * flat, by = ay + Math.sin(up) * len, bz = az + Math.sin(yaw) * flat;
        Kind outer = variant == Variant.ARID ? Kind.STRIPPED : Kind.BARK;
        for (double t = 0; t <= 1; t += .25 / len) {
            double qx = ax + (bx - ax) * t, qy = ay + (by - ay) * t, qz = az + (bz - az) * t, q = ra + (.8 - ra) * t;
            for (int x = (int) Math.floor(qx - q); x <= qx + q; x++)
                for (int y = (int) Math.floor(qy - q); y <= qy + q; y++)
                    for (int z = (int) Math.floor(qz - q); z <= qz + q; z++)
                        if (sq(x + .5 - qx) + sq(y + .5 - qy) + sq(z + .5 - qz) <= q * q + .15 && at(x, y, z) == null)
                            put(x, y, z, outer);
        }
        crown(bx, by, bz, 2.2 + roll(seed, 50 + i) * 1.5, Noise.hash(seed, 402, i));
    }

    private void crown(double cx, double cy, double cz, double w, long s) {
        if (variant == Variant.ARID) return;                                   // dried out: bare
        double keep = variant == Variant.SNOWY ? .55 : variant == Variant.COASTAL ? .4 : .88;
        for (int x = (int) Math.floor(cx - w); x <= cx + w; x++)
            for (int y = (int) Math.floor(cy - w); y <= cy + w; y++)
                for (int z = (int) Math.floor(cz - w); z <= cz + w; z++)
                    if (sq((x + .5 - cx) / w) + sq((y + .5 - cy) / (w * .75)) + sq((z + .5 - cz) / w) <= 1
                            && at(x, y, z) == null && Noise.unit(Noise.hash(s, x, y, z)) < keep) put(x, y, z, Kind.LEAF);
    }

    /** The keeper's room between two plank walls; a door on the axis in each, furniture on the flat floor. */
    private void room() {
        int f = floor[wallA], dx = (int) frame.dx(), dz = (int) frame.dz();
        for (int i = wallA; i <= wallB; i++)
            for (int s = -8; s <= 8; s++) {
                int x = blockX(i, s), z = blockZ(i, s);
                for (int y = f - 4; y < f + 12; y++) {
                    Kind k = kind(x, y, z);
                    if (k != Kind.AIR && k != Kind.PLANKS && k != Kind.STRIPPED) continue;
                    if (i == wallA || i == wallB) {
                        if (k == Kind.AIR) put(x, y, z, Kind.PLANKS);
                    } else if (y == f && k == Kind.AIR) {
                        put(x, y, z, Kind.PLANKS);
                    } else if (y > f && k == Kind.PLANKS) {
                        put(x, y, z, Kind.AIR);
                    }
                }
            }
        for (int wall : new int[] {wallA, wallB}) {
            place(wall, 0, 1, Kind.DOOR_LOWER, dx, dz);
            place(wall, 0, 2, Kind.DOOR_UPPER, dx, dz);
        }
        // Facing of a piece against the wall on side s points back across the room.
        int inX = -dz, inZ = dx;
        place(wallB - 3, 2, 1, Kind.BED_FOOT, dx, dz);
        place(wallB - 2, 2, 1, Kind.BED_HEAD, dx, dz);
        place(wallA + 3, -2, 1, Kind.STOVE, inX, inZ);
        place(wallA + 5, -2, 1, Kind.BARREL, 0, 0);
        place(wallA + 3, 2, 1, Kind.TABLE, 0, 0);
        place(wallB - 2, -2, 1, Kind.CHEST, inX, inZ);
        ceilingLight((wallA + wallB) / 2, 0);
        ceilingLight(wallA + 1, 0);
        ceilingLight(wallB - 1, 0);
        ceilingLight(3, 1);
        chimney(wallA + 3, -2, f);
    }

    private void lights() {
        int count = 2 + (int) (roll(frame.seed(), 6) * 2);
        for (int i = 0; i < count; i++) ceilingLight((int) ((i + .5) * hollow / count), (i & 1) == 0 ? 1 : -1);
    }

    private void chimney(int station, int s, int f) {
        int x = blockX(station, s), z = blockZ(station, s), top = Integer.MIN_VALUE;
        for (int y = f + 2; y < f + 14; y++) {
            Kind k = kind(x, y, z);
            if (k == Kind.BARK || k == Kind.STRIPPED) top = y;
        }
        if (top == Integer.MIN_VALUE) return;
        for (int y = f + 3; y <= top + 2; y++) {
            Kind k = kind(x, y, z);
            if (k == Kind.BARK || k == Kind.STRIPPED || y > top) put(x, y, z, Kind.CHIMNEY);
        }
    }

    /** Turns the highest air block of a column into a light. */
    private void ceilingLight(int station, int s) {
        int x = blockX(station, s), z = blockZ(station, s);
        for (int y = floorY(station) + 10; y > floorY(station) + 1; y--)
            if (kind(x, y, z) == Kind.AIR) {
                put(x, y, z, Kind.LIGHT);
                return;
            }
    }

    int blockX(int station, int s) { return (int) Math.floor(frame.px(station) - frame.dz() * s); }

    int blockZ(int station, int s) { return (int) Math.floor(frame.pz(station) + frame.dx() * s); }

    private void place(int station, int s, int up, Kind kind, int faceX, int faceZ) {
        put(blockX(station, s), floorY(station) + up, blockZ(station, s), kind, faceX, faceZ);
    }

    /** What settles on top of the block at (x,y,z), if the world has air above it. */
    Dressing top(Kind kind, int x, int y, int z) {
        boolean bark = kind == Kind.BARK || kind == Kind.STRIPPED;
        if (!bark && !(kind == Kind.LEAF && variant == Variant.SNOWY)) return Dressing.NONE;
        if (y <= floor[0]) return Dressing.NONE;
        double h = Noise.unit(Noise.hash(frame.seed() + 9, x, y, z));
        return switch (variant) {
            case SNOWY -> Dressing.SNOW;
            // Drifts against the outside only: a full block of sand on the passage floor would shut the keeper's door.
            case ARID -> h < .5 && y < floor[0] + 3 && kind(x, y + 1, z) != Kind.AIR ? Dressing.SAND : Dressing.NONE;
            case LUSH -> h < .7 ? Dressing.MOSS : Dressing.NONE;
            case COASTAL -> h < .2 ? Dressing.MOSS : Dressing.NONE;
            default -> h < .5 ? Dressing.MOSS : h > .985 ? Dressing.MUSHROOM : Dressing.NONE;
        };
    }

    /** What may hang below the block at (x,y,z) where the world has air; hangingLength says how far. */
    Dressing under(Kind kind, int x, int y, int z) {
        // Glow lichen on the ceiling of the passage, in the basin only.
        if (kind == Kind.STRIPPED)
            return variant == Variant.BASIN && Noise.unit(Noise.hash(frame.seed() + 13, x, y, z)) < .06
                ? Dressing.LICHEN : Dressing.NONE;
        if (kind != Kind.BARK) return Dressing.NONE;
        int length = hangingLength(x, y, z);
        if (length == 0) return Dressing.NONE;
        if (variant == Variant.LUSH) return Dressing.VINE;
        // Icicles hang outside only: in the passage they would be in the way, and a keeper's lamps would melt them.
        for (int i = 1; i <= length; i++) if (kind(x, y - i, z) == Kind.AIR) return Dressing.NONE;
        return Dressing.ICICLE;
    }

    int hangingLength(int x, int y, int z) {
        double h = Noise.unit(Noise.hash(frame.seed() + 11, x, y, z));
        if (variant == Variant.LUSH) return h < .35 ? 2 + (int) (h * 12) : 0;
        if (variant == Variant.SNOWY) return h < .25 ? 1 + (int) (h * 8) : 0;
        return 0;
    }

    private static double sq(double a) { return a * a; }
}
