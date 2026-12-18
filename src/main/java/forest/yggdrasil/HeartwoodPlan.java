package forest.yggdrasil;

import java.util.*;

/**
 * Pure Java planner for the 10-floor Heartwood labyrinth inside a giant Yggdrasil tree (v1.1).
 * Uses zero Minecraft classes so all 4 targets (NeoForge/Fabric x 1.21.1/26.4) share identical coordinates.
 *
 * <p>All layout parameters live as constants at the top of this class for easy tuning after playtesting.
 * Once constructed, a {@code HeartwoodPlan} is immutable and stores its block edits packed into per-chunk
 * primitive {@code long[]} arrays (~0.5 MB per tree) for fast, chunk-order-independent decoration.
 */
public final class HeartwoodPlan {
    // ------------------------------------------------------------------ Tunable constants
    static final int FLOORS = 10;
    static final int[] FLOOR_OFFSETS = {96, 80, 64, 48, 32, 16, 0, -16, -32, -48};
    static final int FLOOR_STEP = 16;
    static final int ROOT_HALL_FLOOR = 6;
    static final int VAULT_HALL_FLOOR = 9;

    static final int[] RINGS_UPPER = {10, 17, 24};
    static final int[] RINGS_LOWER = {10, 17, 24, 31};
    static final int CORRIDOR_HALF_W = 1;       // width 3
    static final int CORRIDOR_H = 4;            // ceiling at y+5
    static final int FIGHT_H = 6;
    static final double FIGHT_R = 6.2;
    static final double ROOT_HALL_R = 14.5;
    static final int ROOT_HALL_H = 7;
    static final double VAULT_HALL_R = 15.0;
    static final int VAULT_HALL_H = 8;
    static final int BARK_MARGIN = 5;
    static final int RAY_COUNT = 48;
    static final double CELL_ARC = 12.0;
    static final double LOOP_FRACTION = 0.10;
    static final int MAX_STAIR_DIST = 190;
    static final double MAX_CORE_LIFT_OFFSET = 7.2;

    // Fire-safety minimum spacing between flammable decorations
    static final int FLAMMABLE_H_GAP = 4;
    static final int FLAMMABLE_V_GAP = 7;

    // ------------------------------------------------------------------ Public types
    public enum Zone { DRY_HEART, SAP, ROOT_HALL, SUBROOT, VAULT_HALL }

    /** Facing indices (0=N, 1=E, 2=S, 3=W). */
    public static final int DIR_N = 0, DIR_E = 1, DIR_S = 2, DIR_W = 3;
    public static final int[] DX = {0, 1, 0, -1};
    public static final int[] DZ = {-1, 0, 1, 0};

    /** Block kinds emitted by the pure planner and translated to real BlockStates by Heartwood.java. */
    public enum Kind {
        AIR,
        PLANKS,
        STAIRS,            // meta = facing (0..3)
        WALL_STRIPPED,
        WALL_BARK,
        WALL_MOSS,
        SHROOMLIGHT,
        FROGLIGHT,
        SOUL_SAND,
        BUBBLE_COLUMN,
        GLASS,
        FENCE_GATE,        // meta = facing (0..3)
        MANGROVE_ROOTS,
        MOSS_CARPET,
        COBWEB,
        BARREL,
        BOOKSHELF,
        HANGING_ROOTS,
        IRON_DOOR_LOWER,   // meta = facing (0..3) (unused; kept for enum stability)
        IRON_DOOR_UPPER,   // meta = facing (0..3) (unused; kept for enum stability)
        WOOD_DOOR_LOWER,   // meta = facing (0..3) (unused; kept for enum stability)
        WOOD_DOOR_UPPER,   // meta = facing (0..3) (unused; kept for enum stability)
        STONE_BUTTON,      // meta = facing (0..3)
        WOOD_BUTTON,       // meta = facing (0..3); hidden dark-oak outside button when no Canopy Walk
        STICKY_PISTON,     // meta = facing (0..3) | (extended ? 4 : 0); hidden 1x2 flush bark door piston
        PISTON_HEAD,       // meta = facing (0..3); sticky piston head for pre-closed flush bark door
        COPPER_BULB_LIT,   // waxed copper bulb starting LIT=true (T-flip-flop for 1x2 flush bark door)
        COMPARATOR,        // meta = facing (0..3) | (powered ? 4 : 0) toward input bulb
        REPEATER,          // meta = facing (0..3) | ((delay-1) << 2) | (powered ? 16 : 0)
        REDSTONE_WIRE,     // meta = power (0..15); cross-connected redstone dust inside sealed bark pocket
        BANNER,            // meta = facing (0..3) (unused; kept for enum stability)
        GUIDE_LIGHT,       // floor light leading to the stairs down
        CHEST_KEY,         // meta = facing (0..3)
        CHEST_COMMON,      // meta = facing (0..3)
        CHEST_SECRET,      // meta = facing (0..3)
        LECTERN,           // meta = facing (0..3)
        VAULT,             // meta = facing (0..3)
        SPAWNER_DRY,
        SPAWNER_SAP,
        SPAWNER_SUBROOT,
        SPAWNER_VAULT,
        PLINTH_STONE
    }

    /** Optional Canopy Walk lookout position passed in by the integration layer (null when no walk exists). */
    public record Lookout(int centerX, int y, int centerZ, int entryX, int entryZ) {}

    /** Special interactive/structural point tracked for verification and block-entity placement. */
    public record FeaturePoint(int x, int y, int z, Kind kind, int facing, Zone zone) {}

    // ------------------------------------------------------------------ Packed edit helpers
    // Layout of a packed edit long:
    // bits 0..3   : localX (0..15)
    // bits 4..7   : localZ (0..15)
    // bits 8..19  : y + 1024 (12 bits, supports Y in [-1024..3071])
    // bits 20..27 : kind ordinal (8 bits)
    // bits 28..35 : meta (8 bits)
    public static long packEdit(int lx, int lz, int y, Kind kind, int meta) {
        return ((long) (lx & 15))
            | (((long) (lz & 15)) << 4)
            | (((long) ((y + 1024) & 0xFFF)) << 8)
            | (((long) (kind.ordinal() & 0xFF)) << 20)
            | (((long) (meta & 0xFF)) << 28);
    }

    public static int editLocalX(long e) { return (int) (e & 15L); }
    public static int editLocalZ(long e) { return (int) ((e >>> 4) & 15L); }
    public static int editY(long e) { return (int) ((e >>> 8) & 0xFFFL) - 1024; }
    public static Kind editKind(long e) { return KINDS[(int) ((e >>> 20) & 0xFFL)]; }
    public static int editMeta(long e) { return (int) ((e >>> 28) & 0xFFL); }

    private static final Kind[] KINDS = Kind.values();

    static long packPos(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | ((long) (y + 1024) & 0xFFFL);
    }

    public static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    public static Zone zoneOf(int floor) {
        if (floor <= 2) return Zone.DRY_HEART;
        if (floor <= 5) return Zone.SAP;
        if (floor == ROOT_HALL_FLOOR) return Zone.ROOT_HALL;
        if (floor <= 8) return Zone.SUBROOT;
        return Zone.VAULT_HALL;
    }

    // ------------------------------------------------------------------ Immutable plan outputs
    public final long seed;
    public final int baseY;
    public final boolean hasLookout;
    public final int minX, maxX, minY, maxY, minZ, maxZ;

    // Entry & key anchor points for walkability checks and CanopyWalk rail cutout
    public final int startX, startY, startZ;         // Lookout center (if hasLookout) or Core Lift top / Root Door
    public final int rootDoorX, rootDoorY, rootDoorZ;
    public final int rootDoorOutDir;                 // DIR_N/E/S/W outward normal of the flush 1x2 bark door
    public final int coreLiftTopX, coreLiftTopY, coreLiftTopZ; // valid when !hasLookout
    public final int vaultX, vaultY, vaultZ;
    public final int totalEdits;
    public final int darkStandingPositions;          // verified 0 after S2 lighting pass

    // Columns of the lookout tunnel above the platform floor, where CanopyWalk places nothing
    private final Set<Long> opening;

    // Per-chunk packed edits (canonical order)
    private final Map<Long, long[]> chunkEdits;
    public final List<FeaturePoint> features;
    public final List<int[]> soulSandPositions;
    /** Points at foot height where a wall of the maze must stand (not beside stairs, lifts or fight rooms). */
    public final List<int[]> wallProbes;

    // ------------------------------------------------------------------ Public queries
    public boolean touchesChunk(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        return x0 + 15 >= minX && x0 <= maxX && z0 + 15 >= minZ && z0 <= maxZ;
    }

    public long[] editsInChunk(int cx, int cz) {
        return chunkEdits.get(chunkKey(cx, cz));
    }

    public Set<Long> touchedChunkKeys() {
        return Collections.unmodifiableSet(chunkEdits.keySet());
    }

    /** True if (x,y,z) is inside the 3-block-wide lookout tunnel mouth where CanopyWalk must omit rails/lanterns. */
    public boolean isCanopyOpening(int x, int y, int z) {
        return opening.contains(packPos(x, y, z));
    }

    /** Lookup a single block kind in the finished plan (returns null if untouched). Used by offline verifiers. */
    public Kind blockAt(int x, int y, int z) {
        long[] arr = chunkEdits.get(chunkKey(x >> 4, z >> 4));
        if (arr == null) return null;
        int lx = x & 15, lz = z & 15;
        for (long e : arr) {
            if (editY(e) == y && editLocalX(e) == lx && editLocalZ(e) == lz) return editKind(e);
        }
        return null;
    }

    /** Lookup packed edit at (x,y,z), or -1L if untouched. */
    public long editAt(int x, int y, int z) {
        long[] arr = chunkEdits.get(chunkKey(x >> 4, z >> 4));
        if (arr == null) return -1L;
        int lx = x & 15, lz = z & 15;
        for (long e : arr) {
            if (editY(e) == y && editLocalX(e) == lx && editLocalZ(e) == lz) return e;
        }
        return -1L;
    }

    // ------------------------------------------------------------------ Construction
    public HeartwoodPlan(BasinLayout layout, TreeShape tree, Lookout lookout) {
        this.seed = tree.seed ^ 0x4845415254574F44L; // "HEARTWOD"
        this.baseY = tree.baseY;
        this.hasLookout = lookout != null;

        Builder b = new Builder(layout, tree, lookout, this.seed);
        b.build();

        this.minX = b.minX; this.maxX = b.maxX;
        this.minY = b.minY; this.maxY = b.maxY;
        this.minZ = b.minZ; this.maxZ = b.maxZ;
        this.startX = b.startX; this.startY = b.startY; this.startZ = b.startZ;
        this.rootDoorX = b.rootDoorX; this.rootDoorY = b.rootDoorY; this.rootDoorZ = b.rootDoorZ;
        this.rootDoorOutDir = b.rootDoorOutDir;
        this.coreLiftTopX = b.coreLiftTopX; this.coreLiftTopY = b.coreLiftTopY; this.coreLiftTopZ = b.coreLiftTopZ;
        this.vaultX = b.vaultX; this.vaultY = b.vaultY; this.vaultZ = b.vaultZ;
        this.opening = Set.copyOf(b.opening);
        this.features = List.copyOf(b.features);
        this.soulSandPositions = List.copyOf(b.soulSand);
        this.wallProbes = List.copyOf(b.wallProbes);
        this.darkStandingPositions = b.darkCount;
        this.chunkEdits = b.packByChunk();
        this.totalEdits = b.totalPacked;
    }

    // ------------------------------------------------------------------ Internal Builder
    private static final class Builder {
        final BasinLayout layout;
        final TreeShape tree;
        final Lookout lookout;
        final SplittableRandom rng;
        final int baseY;

        final int[] floorY = new int[FLOORS];
        final double[] centerX = new double[FLOORS];
        final double[] centerZ = new double[FLOORS];
        final double[][] usableR = new double[FLOORS][RAY_COUNT];

        // Lift columns
        int rootLiftX, rootLiftZ;
        int rootLiftDir; // direction from lift into Vault/Root hall
        boolean hasCoreLift;
        int coreLiftX, coreLiftZ;
        int coreLiftDir;

        // Anchors
        int startX, startY, startZ;
        int rootDoorX, rootDoorY, rootDoorZ;
        int rootDoorOutDir;
        int coreLiftTopX, coreLiftTopY, coreLiftTopZ;
        int vaultX, vaultY, vaultZ;
        final Set<Long> opening = new HashSet<>();

        // Voxel grid stored in flat dense array over bounding box around trunk
        final int ox, oy, oz;
        final int sx, sy, sz;
        final byte[] kindGrid;   // 0 = untouched, else kind.ordinal() + 1
        final byte[] metaGrid;
        final byte[] lockGrid;   // bitmask: 1 = protected floor/stair/lift/door, 2 = secret room interior

        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        int totalPacked = 0;
        int darkCount = 0;

        final List<FeaturePoint> features = new ArrayList<>();
        final List<int[]> soulSand = new ArrayList<>();
        final List<int[]> wallProbes = new ArrayList<>();
        final List<int[]> flammableSpots = new ArrayList<>();
        final List<int[]> secretCurtainCenters = new ArrayList<>();

        // Per-floor maze structures
        static final class Cell {
            final int id, ringIdx, sector, r;
            final double a0, a1, aMid;
            final int cx, cz;
            boolean inFightRoom;
            boolean isStairUp, isStairDown, isStairLink;
            boolean isSecret;
            final List<Integer> neighbors = new ArrayList<>(4);
            Cell(int id, int ringIdx, int sector, int r, double a0, double a1, int cx, int cz) {
                this.id = id; this.ringIdx = ringIdx; this.sector = sector; this.r = r;
                this.a0 = a0; this.a1 = a1; this.aMid = 0.5 * (a0 + a1);
                this.cx = cx; this.cz = cz;
            }
        }

        /** radial: joins two rings, through a doorway at angle. Otherwise the shared boundary of two cells of one ring. */
        record Edge(int a, int b, boolean radial, double angle) {}

        /** The openings the maze asked for, per floor. Cells that are not linked keep a wall between them. */
        @SuppressWarnings("unchecked")
        final List<Edge>[] floorLinks = new List[FLOORS];

        @SuppressWarnings("unchecked")
        final List<Cell>[] floorCells = new List[FLOORS];
        final int[] stairUpX = new int[FLOORS], stairUpZ = new int[FLOORS];
        final int[] stairDownX = new int[FLOORS], stairDownZ = new int[FLOORS];
        final boolean[] hasStairUp = new boolean[FLOORS], hasStairDown = new boolean[FLOORS];
        final int[] fightX = new int[FLOORS], fightZ = new int[FLOORS];
        final boolean[] hasFight = new boolean[FLOORS];

        // Trunk/root limbs cached for fast wood membership queries
        final List<TreeShape.Limb> woodLimbs = new ArrayList<>();

        Builder(BasinLayout layout, TreeShape tree, Lookout lookout, long seed) {
            this.layout = layout;
            this.tree = tree;
            this.lookout = lookout;
            this.rng = new SplittableRandom(seed);
            this.baseY = tree.baseY;
            for (TreeShape.Limb l : tree.limbs) {
                if (l.part() == TreeShape.Part.TRUNK || l.part() == TreeShape.Part.ROOT || l.part() == TreeShape.Part.GATE) {
                    woodLimbs.add(l);
                }
            }
            // Dense grid covering ±92 horizontally around treeX/treeZ (covers root tunnel + lookout tunnel)
            // and [baseY - 54 .. baseY + 120] vertically (175 layers).
            int tx = (int) Math.floor(layout.treeX);
            int tz = (int) Math.floor(layout.treeZ);
            this.ox = tx - 96;
            this.oz = tz - 96;
            this.oy = baseY - 56;
            this.sx = 193;
            this.sz = 193;
            this.sy = 178;
            int total = sx * sy * sz;
            this.kindGrid = new byte[total];
            this.metaGrid = new byte[total];
            this.lockGrid = new byte[total];
        }

        boolean inBounds(int x, int y, int z) {
            return x >= ox && x < ox + sx && y >= oy && y < oy + sy && z >= oz && z < oz + sz;
        }

        int idx(int x, int y, int z) {
            return ((y - oy) * sz + (z - oz)) * sx + (x - ox);
        }

        Kind get(int x, int y, int z) {
            if (!inBounds(x, y, z)) return null;
            int v = kindGrid[idx(x, y, z)] & 0xFF;
            return v == 0 ? null : KINDS[v - 1];
        }

        void set(int x, int y, int z, Kind kind) {
            set(x, y, z, kind, 0, false);
        }

        void set(int x, int y, int z, Kind kind, int meta) {
            set(x, y, z, kind, meta, false);
        }

        void set(int x, int y, int z, Kind kind, int meta, boolean lock) {
            if (!inBounds(x, y, z)) return;
            int i = idx(x, y, z);
            if (!lock && (lockGrid[i] & 1) != 0) return;
            kindGrid[i] = (byte) (kind.ordinal() + 1);
            metaGrid[i] = (byte) (meta & 0xFF);
            if (lock) lockGrid[i] |= 1;
            if (x < minX) minX = x; if (x > maxX) maxX = x;
            if (y < minY) minY = y; if (y > maxY) maxY = y;
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z;
        }

        boolean inWood(int x, int y, int z) {
            for (int i = 0; i < woodLimbs.size(); i++) {
                if (woodLimbs.get(i).contains(x, y, z)) return true;
            }
            return false;
        }

        double usableRadiusAt(int floor, double angle) {
            double norm = angle % (2 * Math.PI);
            if (norm < 0) norm += 2 * Math.PI;
            double f = norm / (2 * Math.PI) * RAY_COUNT;
            int i0 = ((int) Math.floor(f)) % RAY_COUNT;
            int i1 = (i0 + 1) % RAY_COUNT;
            double t = f - Math.floor(f);
            return usableR[floor][i0] * (1 - t) + usableR[floor][i1] * t;
        }

        boolean fitsInFloor(int floor, int x, int z, double extraPad) {
            double dx = x + 0.5 - centerX[floor], dz = z + 0.5 - centerZ[floor];
            double dist = Math.hypot(dx, dz);
            return dist + extraPad <= usableRadiusAt(floor, Math.atan2(dz, dx));
        }

        // ------------------------------------------------------------------ Main Build Pipeline
        void build() {
            measureTrunk();
            planLifts();
            planFloorsAndStairs();
            carveAllFloors();
            carveStairs();
            carveEntrances();
            carveLifts();
            placeLootAndFeatures();
            skinWalls();
            placeGuideLights();
            recordWalls();
            applyLightingPass();
        }

        // 1. Measure trunk center & 48-ray usable radius on each floor
        void measureTrunk() {
            for (int f = 0; f < FLOORS; f++) {
                int y = baseY + FLOOR_OFFSETS[f];
                floorY[f] = y;
                if (y <= baseY) {
                    centerX[f] = layout.treeX;
                    centerZ[f] = layout.treeZ;
                } else {
                    double cx = layout.treeX, cz = layout.treeZ;
                    for (TreeShape.Limb l : woodLimbs) {
                        if (l.part() != TreeShape.Part.TRUNK) continue;
                        double y0 = l.ay(), y1 = l.ay() + l.vy();
                        if (y >= Math.min(y0, y1) - 0.5 && y <= Math.max(y0, y1) + 0.5 && Math.abs(l.vy()) > 0.1) {
                            double t = Math.clamp((y - y0) / l.vy(), 0, 1);
                            cx = l.ax() + t * l.vx();
                            cz = l.az() + t * l.vz();
                            break;
                        }
                    }
                    centerX[f] = cx;
                    centerZ[f] = cz;
                }
                for (int k = 0; k < RAY_COUNT; k++) {
                    double a = 2 * Math.PI * k / RAY_COUNT;
                    double cos = Math.cos(a), sin = Math.sin(a);
                    int minR = 64;
                    for (int dy : new int[]{0, 2, 4}) {
                        int r = 0;
                        while (r < 64 && inWood((int) Math.floor(centerX[f] + (r + 1) * cos), y + dy, (int) Math.floor(centerZ[f] + (r + 1) * sin))) {
                            r++;
                        }
                        if (r < minR) minR = r;
                    }
                    usableR[f][k] = Math.max(0, minR - BARK_MARGIN);
                }
            }
        }

        // 2. Plan Root Lift (all trees) and Core Lift (only when no Canopy Walk)
        void planLifts() {
            // Root lift: between ring 0 (10) and ring 1 (17) -> radius 13.5 from (treeX, treeZ)
            // Pick angle that has maximum wood margin at Vault Hall (floor 9) and Root Hall (floor 6)
            double bestA = rng.nextDouble() * 2 * Math.PI;
            double bestScore = -1e9;
            for (int k = 0; k < 24; k++) {
                double a = 2 * Math.PI * k / 24.0;
                int lx = (int) Math.round(layout.treeX + 13.5 * Math.cos(a));
                int lz = (int) Math.round(layout.treeZ + 13.5 * Math.sin(a));
                if (fitsInFloor(VAULT_HALL_FLOOR, lx, lz, 2.5) && fitsInFloor(ROOT_HALL_FLOOR, lx, lz, 2.5)) {
                    // Prefer away from main approaches so root lift doesn't collide with root door tunnel
                    double minApp = Math.PI;
                    for (double app : layout.approaches) {
                        double d = Math.abs(wrapAngle(a - app));
                        if (d < minApp) minApp = d;
                    }
                    if (minApp > bestScore) {
                        bestScore = minApp;
                        bestA = a;
                    }
                }
            }
            rootLiftX = (int) Math.round(layout.treeX + 13.5 * Math.cos(bestA));
            rootLiftZ = (int) Math.round(layout.treeZ + 13.5 * Math.sin(bestA));
            // Door faces inward toward trunk center
            rootLiftDir = cardinalToward(rootLiftX, rootLiftZ, (int) Math.floor(layout.treeX), (int) Math.floor(layout.treeZ));

            hasCoreLift = (lookout == null);
            if (hasCoreLift) {
                // Find integer (x, z) minimizing max distance to center[0..6]
                double avgX = 0, avgZ = 0;
                for (int f = 0; f <= ROOT_HALL_FLOOR; f++) {
                    avgX += centerX[f]; avgZ += centerZ[f];
                }
                avgX /= (ROOT_HALL_FLOOR + 1);
                avgZ /= (ROOT_HALL_FLOOR + 1);
                int bx = (int) Math.round(avgX), bz = (int) Math.round(avgZ);
                double bestMax = 1e9;
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        int tx = bx + dx, tz = bz + dz;
                        double worst = 0;
                        for (int f = 0; f <= ROOT_HALL_FLOOR; f++) {
                            double d = Math.hypot(tx + 0.5 - centerX[f], tz + 0.5 - centerZ[f]);
                            if (d > worst) worst = d;
                        }
                        if (worst < bestMax) {
                            bestMax = worst;
                            coreLiftX = tx;
                            coreLiftZ = tz;
                        }
                    }
                }
                coreLiftDir = DIR_S;
                coreLiftTopX = coreLiftX + DX[coreLiftDir] * 2;
                coreLiftTopY = floorY[0] + 1;
                coreLiftTopZ = coreLiftZ + DZ[coreLiftDir] * 2;
            }
        }

        // 3. Build ring-sector graphs, fight rooms, spanning trees, and stair positions
        void planFloorsAndStairs() {
            // Entry onto floor 0
            if (lookout != null) {
                // Entry spiral stair from lookout drops onto ring 1 (r=17) or ring 0 (r=10) of floor 0
                double a = Math.atan2(lookout.centerZ - centerZ[0], lookout.centerX - centerX[0]);
                int entryR = usableRadiusAt(0, a) >= 20 ? 17 : 10;
                stairUpX[0] = (int) Math.round(centerX[0] + entryR * Math.cos(a));
                stairUpZ[0] = (int) Math.round(centerZ[0] + entryR * Math.sin(a));
                hasStairUp[0] = true;
            } else {
                // The player arrives by the core lift, so the way down is the cell farthest from it.
                stairUpX[0] = coreLiftX;
                stairUpZ[0] = coreLiftZ;
                hasStairUp[0] = false;
            }

            for (int f = 0; f < FLOORS; f++) {
                if (f == ROOT_HALL_FLOOR || f == VAULT_HALL_FLOOR) {
                    floorCells[f] = List.of();
                    if (f == ROOT_HALL_FLOOR) {
                        // Choose down-stair from Root Hall (f=6) to Floor 7 (ring 0, r=10)
                        // Pick angle away from up-stair (from f=5), rootLift, coreLift, and approaches
                        double bestA = 0;
                        double bestDist = -1;
                        for (int k = 0; k < 24; k++) {
                            double a = 2 * Math.PI * k / 24.0;
                            int sx = (int) Math.round(centerX[7] + 10 * Math.cos(a));
                            int sz = (int) Math.round(centerZ[7] + 10 * Math.sin(a));
                            if (!clearOfShafts(sx, sz, 6, 7)) continue;
                            double d = hasStairUp[6] ? Math.hypot(sx - stairUpX[6], sz - stairUpZ[6]) : 10.0;
                            if (d > bestDist) {
                                bestDist = d;
                                bestA = a;
                            }
                        }
                        stairDownX[6] = (int) Math.round(centerX[7] + 10 * Math.cos(bestA));
                        stairDownZ[6] = (int) Math.round(centerZ[7] + 10 * Math.sin(bestA));
                        hasStairDown[6] = true;
                        stairUpX[7] = stairDownX[6];
                        stairUpZ[7] = stairDownZ[6];
                        hasStairUp[7] = true;
                    }
                    continue;
                }

                // Maze floor: build cells on rings
                int[] rings = (f < ROOT_HALL_FLOOR) ? RINGS_UPPER : RINGS_LOWER;
                List<Cell> cells = new ArrayList<>();
                int id = 0;
                for (int ri = 0; ri < rings.length; ri++) {
                    int r = rings[ri];
                    int n = Math.max(6, (int) Math.round(2 * Math.PI * r / CELL_ARC));
                    double step = 2 * Math.PI / n;
                    for (int s = 0; s < n; s++) {
                        double a0 = s * step, a1 = (s + 1) * step, aMid = 0.5 * (a0 + a1);
                        int cx = (int) Math.round(centerX[f] + r * Math.cos(aMid));
                        int cz = (int) Math.round(centerZ[f] + r * Math.sin(aMid));
                        if (!fitsInFloor(f, cx, cz, CORRIDOR_HALF_W + 1.5)) continue;
                        // Ensure ring 0 cells never collide with core lift
                        if (hasCoreLift && f < ROOT_HALL_FLOOR && Math.hypot(cx - coreLiftX, cz - coreLiftZ) < 4.0) continue;
                        cells.add(new Cell(id++, ri, s, r, a0, a1, cx, cz));
                    }
                }
                floorCells[f] = cells;

                // Mark up-stair cell
                Cell upCell = nearestCell(cells, stairUpX[f], stairUpZ[f]);
                if (upCell != null) {
                    upCell.isStairUp = true;
                    if (hasStairUp[f] && f > 0) {
                        // Keep exact alignment with floor f-1's down stair
                    }
                }

                // Place 1 Fight Room per maze floor (total 8 fight rooms)
                placeFightRoom(f, cells, rings);

                // Build graph edges (same-ring neighbors + radial neighbors)
                List<Edge> allEdges = new ArrayList<>();
                for (int i = 0; i < cells.size(); i++) {
                    Cell a = cells.get(i);
                    for (int j = i + 1; j < cells.size(); j++) {
                        Cell b = cells.get(j);
                        if (a.ringIdx == b.ringIdx) {
                            int n = Math.max(6, (int) Math.round(2 * Math.PI * a.r / CELL_ARC));
                            int diff = Math.abs(a.sector - b.sector);
                            if (diff == 1 || diff == n - 1) {
                                double boundary = (diff == 1) ? Math.max(a.a0, b.a0) : 0.0;
                                allEdges.add(new Edge(a.id, b.id, false, boundary));
                            }
                        } else if (Math.abs(a.ringIdx - b.ringIdx) == 1) {
                            // The doorway lies where the two arcs overlap, clear of both side walls.
                            double half = (a.a1 - a.a0) / 2, otherHalf = (b.a1 - b.a0) / 2;
                            double m = wrapAngle(b.aMid - a.aMid);
                            double pad = (CORRIDOR_HALF_W + 1.6) / Math.min(a.r, b.r);
                            double lo = Math.max(-half, m - otherHalf) + pad, hi = Math.min(half, m + otherHalf) - pad;
                            if (hi < lo) continue;
                            double angle = a.aMid + (lo + hi) / 2;
                            double mid = (a.r + b.r) / 2.0;
                            // Don't open radial corridor straight through rootLift on floors 7-8
                            if (f >= 7 && Math.hypot(centerX[f] + mid * Math.cos(angle) - rootLiftX,
                                    centerZ[f] + mid * Math.sin(angle) - rootLiftZ) < 3.5) continue;
                            allEdges.add(new Edge(a.id, b.id, true, angle));
                        }
                    }
                }

                // Shuffle edges & run Kruskal union-find
                UnionFind uf = new UnionFind(cells.size());
                List<Edge> links = new ArrayList<>();
                floorLinks[f] = links;
                // First merge all cells inside the fight room into one group
                int firstFight = -1;
                for (Cell c : cells) {
                    if (c.inFightRoom) {
                        if (firstFight < 0) firstFight = c.id;
                        else uf.union(firstFight, c.id);
                    }
                }
                // Connect fight-room neighbors automatically in graph
                for (Edge e : allEdges) {
                    if (cells.get(e.a).inFightRoom && cells.get(e.b).inFightRoom) {
                        cells.get(e.a).neighbors.add(e.b);
                        cells.get(e.b).neighbors.add(e.a);
                        links.add(e);
                    }
                }
                shuffle(allEdges, rng);
                List<Edge> remaining = new ArrayList<>();
                for (Edge e : allEdges) {
                    if (uf.union(e.a, e.b)) {
                        cells.get(e.a).neighbors.add(e.b);
                        cells.get(e.b).neighbors.add(e.a);
                        links.add(e);
                    } else {
                        remaining.add(e);
                    }
                }
                // Guarantee the entire floor is a single connected component even on asymmetric narrow trunks
                for (int i = 0; i < cells.size(); i++) {
                    if (uf.find(i) == uf.find(0)) continue;
                    Cell a = cells.get(i);
                    Cell best = null;
                    double bestD = 1e9;
                    for (int j = 0; j < cells.size(); j++) {
                        if (uf.find(j) != uf.find(0)) continue;
                        Cell b = cells.get(j);
                        double d = Math.hypot(a.cx - b.cx, a.cz - b.cz);
                        if (d < bestD) { bestD = d; best = b; }
                    }
                    if (best != null) {
                        uf.union(a.id, best.id);
                        a.neighbors.add(best.id);
                        best.neighbors.add(a.id);
                        // Not geometric neighbours: a straight passage between the two cell centres.
                        links.add(new Edge(a.id, best.id, true, Double.NaN));
                    }
                }
                // Open 10% of remaining walls for loops
                int loops = Math.max(1, (int) Math.round(remaining.size() * LOOP_FRACTION));
                for (int i = 0; i < Math.min(loops, remaining.size()); i++) {
                    Edge e = remaining.get(i);
                    cells.get(e.a).neighbors.add(e.b);
                    cells.get(e.b).neighbors.add(e.a);
                    links.add(e);
                }

                // Pick Down-Stair cell (connects floor f -> floor f+1)
                int nextF = f + 1;
                int[] dist = bfsCellDist(cells, upCell != null ? upCell.id : 0);
                Cell bestDown = null;
                int bestDist = -1;
                for (Cell c : cells) {
                    if (c.isStairUp || c.inFightRoom) continue;
                    // For nextF == ROOT_HALL or VAULT_HALL, down-stair must land inside the hall (r <= 12)
                    if (nextF == ROOT_HALL_FLOOR || nextF == VAULT_HALL_FLOOR) {
                        double dHall = Math.hypot(c.cx + 0.5 - centerX[nextF], c.cz + 0.5 - centerZ[nextF]);
                        if (dHall > 12.0 || dHall < 5.5) continue;
                    } else {
                        if (!fitsInFloor(nextF, c.cx, c.cz, 4.0)) continue;
                    }
                    if (!clearOfShafts(c.cx, c.cz, f, nextF)) continue;
                    int blockDist = dist[c.id] * 12;
                    int score = (blockDist <= MAX_STAIR_DIST) ? blockDist : (MAX_STAIR_DIST - (blockDist - MAX_STAIR_DIST) / 4);
                    if (score > bestDist) {
                        bestDist = score;
                        bestDown = c;
                    }
                }
                // Fallback if strict distance/fight filter found none: pick any valid cell inside next floor
                if (bestDown == null) {
                    for (Cell c : cells) {
                        if (c.isStairUp) continue;
                        if (nextF == ROOT_HALL_FLOOR || nextF == VAULT_HALL_FLOOR) {
                            double dHall = Math.hypot(c.cx + 0.5 - centerX[nextF], c.cz + 0.5 - centerZ[nextF]);
                            if (dHall > 13.5 || dHall < 4.0) continue;
                        } else if (!fitsInFloor(nextF, c.cx, c.cz, 2.5)) continue;
                        if (!clearOfShafts(c.cx, c.cz, f, nextF)) continue;
                        bestDown = c;
                        break;
                    }
                }
                // Ultimate fallback: pick closest cell to next floor center that still clears shafts
                if (bestDown == null && !cells.isEmpty()) {
                    double bestD = 1e9;
                    for (Cell c : cells) {
                        if (!clearOfShafts(c.cx, c.cz, f, nextF)) continue;
                        double d = Math.hypot(c.cx - centerX[nextF], c.cz - centerZ[nextF]);
                        if (d < bestD) { bestD = d; bestDown = c; }
                    }
                    if (bestDown == null) {
                        bestDown = nearestCell(cells, (int) Math.floor(centerX[nextF]), (int) Math.floor(centerZ[nextF]));
                    }
                }
                if (bestDown != null) {
                    bestDown.isStairDown = true;
                    stairDownX[f] = bestDown.cx;
                    stairDownZ[f] = bestDown.cz;
                    hasStairDown[f] = true;
                    stairUpX[nextF] = bestDown.cx;
                    stairUpZ[nextF] = bestDown.cz;
                    hasStairUp[nextF] = true;
                }
            }
        }

        void placeFightRoom(int f, List<Cell> cells, int[] rings) {
            if (rings.length < 2) return;
            // Pick midpoint radius between two adjacent rings (prefer ring 0-1 or 1-2)
            double midR = (f >= 7 && usableRadiusAt(f, 0) >= 29) ? 20.5 : 13.5;
            double bestA = 0;
            boolean found = false;
            double bestScore = -1e9;
            for (int k = 0; k < 24; k++) {
                double a = 2 * Math.PI * k / 24.0 + rng.nextDouble() * 0.1;
                int fx = (int) Math.round(centerX[f] + midR * Math.cos(a));
                int fz = (int) Math.round(centerZ[f] + midR * Math.sin(a));
                if (!fitsInFloor(f, fx, fz, FIGHT_R + 1.0)) continue;
                if (hasStairUp[f] && Math.hypot(fx - stairUpX[f], fz - stairUpZ[f]) < FIGHT_R + 6.0) continue;
                if (hasCoreLift && f < ROOT_HALL_FLOOR && Math.hypot(fx - coreLiftX, fz - coreLiftZ) < FIGHT_R + 4.0) continue;
                if (f >= 7 && Math.hypot(fx - rootLiftX, fz - rootLiftZ) < FIGHT_R + 4.0) continue;
                double dUp = hasStairUp[f] ? Math.hypot(fx - stairUpX[f], fz - stairUpZ[f]) : 20.0;
                double score = dUp + rng.nextDouble() * 4.0;
                if (score > bestScore) {
                    bestScore = score;
                    bestA = a;
                    found = true;
                }
            }
            if (!found) return;
            fightX[f] = (int) Math.round(centerX[f] + midR * Math.cos(bestA));
            fightZ[f] = (int) Math.round(centerZ[f] + midR * Math.sin(bestA));
            hasFight[f] = true;
            for (Cell c : cells) {
                if (Math.hypot(c.cx - fightX[f], c.cz - fightZ[f]) <= FIGHT_R + 2.4) {
                    c.inFightRoom = true;
                }
            }
        }

        boolean clearOfShafts(int x, int z, int f, int nextF) {
            if (hasCoreLift && f <= ROOT_HALL_FLOOR && Math.abs(x - coreLiftX) <= 4 && Math.abs(z - coreLiftZ) <= 4) return false;
            if ((f >= ROOT_HALL_FLOOR || nextF >= ROOT_HALL_FLOOR) && Math.abs(x - rootLiftX) <= 4 && Math.abs(z - rootLiftZ) <= 4) return false;
            if (hasStairUp[f] && Math.abs(x - stairUpX[f]) <= 5 && Math.abs(z - stairUpZ[f]) <= 5) return false;
            return true;
        }

        Cell nearestCell(List<Cell> cells, int x, int z) {
            Cell best = null;
            double bestD = 1e9;
            for (Cell c : cells) {
                double d = Math.hypot(c.cx - x, c.cz - z);
                if (d < bestD) { bestD = d; best = c; }
            }
            return best;
        }

        int[] bfsCellDist(List<Cell> cells, int startId) {
            int[] dist = new int[cells.size()];
            Arrays.fill(dist, Integer.MAX_VALUE / 4);
            if (cells.isEmpty()) return dist;
            ArrayDeque<Integer> q = new ArrayDeque<>();
            dist[startId] = 0;
            q.add(startId);
            while (!q.isEmpty()) {
                int u = q.poll();
                for (int v : cells.get(u).neighbors) {
                    if (dist[v] > dist[u] + 1) {
                        dist[v] = dist[u] + 1;
                        q.add(v);
                    }
                }
            }
            return dist;
        }

        // 4. Carve all 10 floors (corridors, fight rooms, Root Hall, Vault Hall)
        void carveAllFloors() {
            for (int f = 0; f < FLOORS; f++) {
                int y = floorY[f];
                if (f == ROOT_HALL_FLOOR) {
                    carveCylinder(centerX[f], centerZ[f], y, ROOT_HALL_R, ROOT_HALL_H);
                    continue;
                }
                if (f == VAULT_HALL_FLOOR) {
                    carveCylinder(centerX[f], centerZ[f], y, VAULT_HALL_R, VAULT_HALL_H);
                    // Central Vault plinth
                    vaultX = (int) Math.floor(centerX[f]);
                    vaultY = y + 2;
                    vaultZ = (int) Math.floor(centerZ[f]);
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            set(vaultX + dx, y + 1, vaultZ + dz, Kind.PLINTH_STONE, 0, true);
                        }
                    }
                    // 6 root pillars at radius 9.5 around vault (skipping any near stair arrival or root lift)
                    for (int p = 0; p < 6; p++) {
                        double a = 2 * Math.PI * p / 6.0;
                        int px = (int) Math.round(centerX[f] + 9.5 * Math.cos(a));
                        int pz = (int) Math.round(centerZ[f] + 9.5 * Math.sin(a));
                        if (hasStairUp[f] && Math.hypot(px - stairUpX[f], pz - stairUpZ[f]) < 4.5) continue;
                        if (Math.hypot(px - rootLiftX, pz - rootLiftZ) < 4.5) continue;
                        for (int dy = 1; dy <= VAULT_HALL_H; dy++) {
                            set(px, y + dy, pz, Kind.WALL_BARK, 0, true);
                        }
                    }
                    continue;
                }

                // Maze floor: ring corridors with a wall at every cell boundary the maze did not open
                List<Cell> cells = floorCells[f];
                carveRings(f, y, cells);
                for (Edge e : floorLinks[f]) {
                    if (!e.radial) continue;
                    Cell a = cells.get(e.a), b = cells.get(e.b);
                    if (Double.isNaN(e.angle)) carveLine(a.cx, a.cz, b.cx, b.cz, y, CORRIDOR_HALF_W, CORRIDOR_H);
                    else carveRadial(centerX[f], centerZ[f], y, Math.min(a.r, b.r), Math.max(a.r, b.r), e.angle);
                }

                // Carve fight room (circle R=6.2, height 6) + 2 pillars hugging the inter-ring wood wall (never blocking doorways)
                if (hasFight[f]) {
                    carveCylinder(fightX[f] + 0.5, fightZ[f] + 0.5, y, FIGHT_R, FIGHT_H);
                    double radX = fightX[f] + 0.5 - centerX[f], radZ = fightZ[f] + 0.5 - centerZ[f];
                    double radLen = Math.max(1.0, Math.hypot(radX, radZ));
                    double tanX = -radZ / radLen, tanZ = radX / radLen;
                    Kind pillarKind = (zoneOf(f) == Zone.SUBROOT) ? Kind.WALL_BARK : Kind.WALL_STRIPPED;
                    for (int side : new int[]{-1, 1}) {
                        int px = (int) Math.round(fightX[f] + tanX * 4.2 * side);
                        int pz = (int) Math.round(fightZ[f] + tanZ * 4.2 * side);
                        if (hasStairUp[f] && Math.hypot(px - stairUpX[f], pz - stairUpZ[f]) < 4.5) continue;
                        if (hasStairDown[f] && Math.hypot(px - stairDownX[f], pz - stairDownZ[f]) < 4.5) continue;
                        if (Math.hypot(px - fightX[f], pz - fightZ[f]) < 3.0) continue;
                        for (int dy = 1; dy <= FIGHT_H; dy++) {
                            set(px, y + dy, pz, pillarKind, 0, false);
                        }
                    }
                }

                // Stamp stair shafts BEFORE connecting top/bottom entryways so entry/exit always stay clear
            }
        }

        /** Where two neighbouring cells of a ring were not linked, the middle of the wall between them. */
        void recordWalls() {
            for (int f = 0; f < FLOORS; f++) {
                if (f == ROOT_HALL_FLOOR || f == VAULT_HALL_FLOOR) continue;
                Set<Long> open = new HashSet<>();
                for (Edge e : floorLinks[f]) open.add(pairKey(e.a, e.b));
                List<Cell> cells = floorCells[f];
                for (Cell a : cells) {
                    for (Cell b : cells) {
                        if (a.r != b.r || Math.abs(wrapAngle(a.a1 - b.a0)) > 1e-6 || open.contains(pairKey(a.id, b.id))) continue;
                        int x = (int) Math.floor(centerX[f] + a.r * Math.cos(a.a1)), z = (int) Math.floor(centerZ[f] + a.r * Math.sin(a.a1));
                        if (hasStairUp[f] && Math.hypot(x - stairUpX[f], z - stairUpZ[f]) < 8) continue;
                        if (hasStairDown[f] && Math.hypot(x - stairDownX[f], z - stairDownZ[f]) < 8) continue;
                        if (hasFight[f] && Math.hypot(x - fightX[f], z - fightZ[f]) < FIGHT_R + 2.5) continue;
                        if (Math.hypot(x - rootLiftX, z - rootLiftZ) < 6) continue;
                        if (hasCoreLift && Math.hypot(x - coreLiftX, z - coreLiftZ) < 7) continue;
                        wallProbes.add(new int[]{x, floorY[f] + 1, z});
                    }
                }
            }
        }

        /** Half the thickness of the wall left between two cells of one ring. */
        static final double WALL_HALF = 1.0;

        void carveRings(int f, int y, List<Cell> cells) {
            Set<Long> open = new HashSet<>();
            for (Edge e : floorLinks[f]) if (!e.radial) open.add(pairKey(e.a, e.b));
            Map<Integer, List<Cell>> byRing = new HashMap<>();
            double outer = 0;
            for (Cell c : cells) {
                byRing.computeIfAbsent(c.r, k -> new ArrayList<>()).add(c);
                outer = Math.max(outer, c.r);
            }
            int reach = (int) Math.ceil(outer) + CORRIDOR_HALF_W + 1;
            int bx = (int) Math.floor(centerX[f]), bz = (int) Math.floor(centerZ[f]);
            for (int x = bx - reach; x <= bx + reach; x++) {
                for (int z = bz - reach; z <= bz + reach; z++) {
                    double dx = x + 0.5 - centerX[f], dz = z + 0.5 - centerZ[f];
                    double d = Math.hypot(dx, dz);
                    double a = Math.atan2(dz, dx);
                    if (a < 0) a += 2 * Math.PI;
                    for (Map.Entry<Integer, List<Cell>> ring : byRing.entrySet()) {
                        if (Math.abs(d - ring.getKey()) > CORRIDOR_HALF_W + 0.5) continue;
                        for (Cell c : ring.getValue()) {
                            if (a < c.a0 || a >= c.a1) continue;
                            if (walled(ring.getValue(), c, a, d, open)) continue;
                            set(x, y, z, Kind.PLANKS);
                            for (int dy = 1; dy <= CORRIDOR_H; dy++) set(x, y + dy, z, Kind.AIR);
                        }
                    }
                }
            }
        }

        /** Whether (angle a, radius d) lies in the wall on either end of cell c. */
        private boolean walled(List<Cell> ring, Cell c, double a, double d, Set<Long> open) {
            for (int side = 0; side < 2; side++) {
                double boundary = side == 0 ? c.a0 : c.a1;
                if (Math.abs(wrapAngle(a - boundary)) * d >= WALL_HALF) continue;
                Cell other = null;
                for (Cell o : ring) {
                    if (o != c && Math.abs(wrapAngle((side == 0 ? o.a1 : o.a0) - boundary)) < 1e-6) other = o;
                }
                if (other == null || !open.contains(pairKey(c.id, other.id))) return true;
            }
            return false;
        }

        static long pairKey(int a, int b) {
            return ((long) Math.min(a, b) << 32) | Math.max(a, b);
        }

        /** A straight doorway, three wide, from one ring to the next. */
        void carveRadial(double cx, double cz, int y, int r0, int r1, double angle) {
            double ux = Math.cos(angle), uz = Math.sin(angle);
            int x0 = (int) Math.floor(cx + Math.min(r0 * ux, r1 * ux)) - 3, x1 = (int) Math.ceil(cx + Math.max(r0 * ux, r1 * ux)) + 3;
            int z0 = (int) Math.floor(cz + Math.min(r0 * uz, r1 * uz)) - 3, z1 = (int) Math.ceil(cz + Math.max(r0 * uz, r1 * uz)) + 3;
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    double dx = x + 0.5 - cx, dz = z + 0.5 - cz;
                    double along = dx * ux + dz * uz, across = -dx * uz + dz * ux;
                    if (along < r0 || along > r1 || Math.abs(across) > CORRIDOR_HALF_W + 0.5) continue;
                    set(x, y, z, Kind.PLANKS);
                    for (int dy = 1; dy <= CORRIDOR_H; dy++) set(x, y + dy, z, Kind.AIR);
                }
            }
        }

        void carveCylinder(double cx, double cz, int y, double r, int h) {
            int rInt = (int) Math.ceil(r);
            int x0 = (int) Math.floor(cx) - rInt, x1 = (int) Math.floor(cx) + rInt;
            int z0 = (int) Math.floor(cz) - rInt, z1 = (int) Math.floor(cz) + rInt;
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (Math.hypot(x + 0.5 - cx, z + 0.5 - cz) <= r) {
                        set(x, y, z, Kind.PLANKS);
                        for (int dy = 1; dy <= h; dy++) set(x, y + dy, z, Kind.AIR);
                    }
                }
            }
        }

        void carveArc(double cx, double cz, int y, int r, double a0, double a1, int halfW, int h) {
            double span = Math.abs(a1 - a0);
            int steps = Math.max(4, (int) Math.ceil(span * r * 1.5));
            for (int i = 0; i <= steps; i++) {
                double a = a0 + (a1 - a0) * i / steps;
                int px = (int) Math.round(cx + r * Math.cos(a));
                int pz = (int) Math.round(cz + r * Math.sin(a));
                stampBrush(px, y, pz, halfW, h);
            }
        }

        void carveLine(int x0, int z0, int x1, int z1, int y, int halfW, int h) {
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(x1 - x0, z1 - z0) * 1.5));
            for (int i = 0; i <= steps; i++) {
                int px = (int) Math.round(x0 + (x1 - x0) * (double) i / steps);
                int pz = (int) Math.round(z0 + (z1 - z0) * (double) i / steps);
                stampBrush(px, y, pz, halfW, h);
            }
        }

        void stampBrush(int px, int y, int pz, int halfW, int h) {
            for (int dx = -halfW; dx <= halfW; dx++) {
                for (int dz = -halfW; dz <= halfW; dz++) {
                    set(px + dx, y, pz + dz, Kind.PLANKS);
                    for (int dy = 1; dy <= h; dy++) set(px + dx, y + dy, pz + dz, Kind.AIR);
                }
            }
        }

        // 5. Stamp 5x5 spiral stairs around 3x3 core between floors
        // Perimeter of 5x5 (16 positions clockwise):
        // North side (-2,-2)->(2,-2), East (2,-1)->(2,2), South (1,2)->(-2,2), West (-2,1)->(-2,-1)
        private static final int[][] SPIRAL_RING = {
            {-2,-2}, {-1,-2}, {0,-2}, {1,-2},
            { 2,-2}, { 2,-1}, {2, 0}, {2, 1},
            { 2, 2}, { 1, 2}, {0, 2}, {-1,2},
            {-2, 2}, {-2, 1}, {-2,0}, {-2,-1}
        };
        private static final int[] SPIRAL_ASCENT_DIR = {
            // When descending clockwise (index increasing), ascending is counter-clockwise (facing previous step)
            -1, DIR_W, DIR_W, DIR_W,
            -1, DIR_N, DIR_N, DIR_N,
            -1, DIR_E, DIR_E, DIR_E,
            -1, DIR_S, DIR_S, DIR_S
        };

        void carveStairs() {
            for (int f = 0; f < FLOORS - 1; f++) {
                if (!hasStairDown[f]) continue;
                int sx = stairDownX[f], sz = stairDownZ[f];
                int[] targetTop = floorTarget(f, sx, sz);
                int startCorner = bestCornerToward(sx, sz, targetTop[0], targetTop[1]);
                int[] exit = stampSpiralShaft(sx, sz, floorY[f], floorY[f + 1], zoneOf(f), startCorner);
                // Connect top entry corner to floor f (routing around 3x3 core)
                int entryX = sx + SPIRAL_RING[startCorner][0];
                int entryZ = sz + SPIRAL_RING[startCorner][1];
                connectAroundCore(f, entryX, entryZ, sx, sz, floorY[f]);
                // Connect bottom exit step to floor f+1 (routing around 3x3 core)
                connectAroundCore(f + 1, exit[0], exit[1], sx, sz, floorY[f + 1]);
            }
        }

        int[] floorTarget(int f, int fromX, int fromZ) {
            if (f == ROOT_HALL_FLOOR || f == VAULT_HALL_FLOOR || floorCells[f].isEmpty()) {
                return new int[]{(int) Math.floor(centerX[f]), (int) Math.floor(centerZ[f])};
            }
            Cell nearest = nearestCell(floorCells[f], fromX, fromZ);
            nearest.isStairLink = true;
            return new int[]{nearest.cx, nearest.cz};
        }

        int bestCornerToward(int sx, int sz, int tx, int tz) {
            int best = 0;
            double bestD = 1e9;
            for (int ci : new int[]{0, 4, 8, 12}) {
                int cx = sx + SPIRAL_RING[ci][0], cz = sz + SPIRAL_RING[ci][1];
                double d = Math.hypot(cx - tx, cz - tz);
                if (d < bestD) { bestD = d; best = ci; }
            }
            return best;
        }

        void connectAroundCore(int f, int fromX, int fromZ, int coreX, int coreZ, int y) {
            int[] target = floorTarget(f, fromX, fromZ);
            int tx = target[0], tz = target[1];
            // Step outward from the 5x5 edge first so we never clip the 3x3 core
            int outX = Integer.signum(fromX - coreX);
            int outZ = Integer.signum(fromZ - coreZ);
            int midX = fromX + outX * 2;
            int midZ = fromZ + outZ * 2;
            carveUnlockedLine(fromX, fromZ, midX, midZ, y);
            // If straight line from mid to target passes near core, route via an L-bend outside the core
            if (segmentHitsBox(midX, midZ, tx, tz, coreX - 2, coreZ - 2, coreX + 2, coreZ + 2)) {
                int bendX = (Math.abs(midX - coreX) >= Math.abs(midZ - coreZ)) ? midX : tx;
                int bendZ = (Math.abs(midX - coreX) >= Math.abs(midZ - coreZ)) ? tz : midZ;
                if (segmentHitsBox(midX, midZ, bendX, bendZ, coreX - 2, coreZ - 2, coreX + 2, coreZ + 2)
                    || segmentHitsBox(bendX, bendZ, tx, tz, coreX - 2, coreZ - 2, coreX + 2, coreZ + 2)) {
                    bendX = (bendX == midX) ? tx : midX;
                    bendZ = (bendZ == tz) ? midZ : tz;
                }
                carveUnlockedLine(midX, midZ, bendX, bendZ, y);
                carveUnlockedLine(bendX, bendZ, tx, tz, y);
            } else {
                carveUnlockedLine(midX, midZ, tx, tz, y);
            }
        }

        boolean segmentHitsBox(int x0, int z0, int x1, int z1, int bx0, int bz0, int bx1, int bz1) {
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(x1 - x0, z1 - z0) * 2));
            for (int i = 0; i <= steps; i++) {
                int x = (int) Math.round(x0 + (x1 - x0) * (double) i / steps);
                int z = (int) Math.round(z0 + (z1 - z0) * (double) i / steps);
                if (x >= bx0 && x <= bx1 && z >= bz0 && z <= bz1) return true;
            }
            return false;
        }

        void carveUnlockedLine(int x0, int z0, int x1, int z1, int y) {
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(x1 - x0, z1 - z0) * 1.5));
            for (int i = 0; i <= steps; i++) {
                int px = (int) Math.round(x0 + (x1 - x0) * (double) i / steps);
                int pz = (int) Math.round(z0 + (z1 - z0) * (double) i / steps);
                stampBrush(px, y, pz, 1, 3);
            }
        }

        int[] stampSpiralShaft(int sx, int sz, int topY, int botY, Zone zone, int startCorner) {
            int drop = topY - botY;
            if (drop <= 0) return new int[]{sx + SPIRAL_RING[startCorner][0], sz + SPIRAL_RING[startCorner][1]};
            Kind coreKind = (zone == Zone.SUBROOT || zone == Zone.VAULT_HALL) ? Kind.WALL_BARK : Kind.WALL_STRIPPED;
            Kind lightKind = (zone == Zone.SAP) ? Kind.FROGLIGHT : Kind.SHROOMLIGHT;

            // 3x3 solid core from botY to topY+4 with embedded lights every 4 blocks so stairwells are always bright!
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int y = botY; y <= topY + 4; y++) {
                        boolean isLamp = ((dx == 0 && Math.abs(dz) == 1) || (dz == 0 && Math.abs(dx) == 1))
                            && Math.floorMod(y - botY, 4) == 2;
                        set(sx + dx, y, sz + dz, isLamp ? lightKind : coreKind, 0, true);
                    }
                }
            }

            // Walk down clockwise around SPIRAL_RING starting at startCorner:
            // Each straight side places 3 STAIRS at curY, curY-1, curY-2 (flush with preceding corner),
            // and each corner places flat PLANKS at curY (0.5 block smooth drop from previous stair).
            // Loop stops with final STAIRS at botY+1 stepping smoothly down onto floor botY.
            int curY = topY;
            int stepIdx = startCorner & 15;
            int entryDx = SPIRAL_RING[stepIdx][0], entryDz = SPIRAL_RING[stepIdx][1];
            set(sx + entryDx, topY, sz + entryDz, Kind.PLANKS, 0, true);
            for (int h = 1; h <= 3; h++) set(sx + entryDx, topY + h, sz + entryDz, Kind.AIR, 0, true);

            int safety = 0;
            while (curY > botY && safety++ < 64) {
                stepIdx = (stepIdx + 1) & 15;
                int dx = SPIRAL_RING[stepIdx][0], dz = SPIRAL_RING[stepIdx][1];
                int ascent = SPIRAL_ASCENT_DIR[stepIdx];
                if (ascent >= 0) {
                    set(sx + dx, curY, sz + dz, Kind.STAIRS, ascent, true);
                    set(sx + dx, curY - 1, sz + dz, coreKind, 0, false);
                    for (int h = 1; h <= 3; h++) {
                        set(sx + dx, curY + h, sz + dz, Kind.AIR, 0, true);
                    }
                    curY--;
                } else {
                    set(sx + dx, curY, sz + dz, Kind.PLANKS, 0, true);
                    set(sx + dx, curY - 1, sz + dz, coreKind, 0, false);
                    for (int h = 1; h <= 3; h++) {
                        set(sx + dx, curY + h, sz + dz, Kind.AIR, 0, true);
                    }
                }
            }

            int exitDx = SPIRAL_RING[stepIdx][0], exitDz = SPIRAL_RING[stepIdx][1];
            // Strictly orthogonal outward direction from the 5x5 perimeter (never diagonal!)
            int outX = (Math.abs(exitDx) == 2) ? Integer.signum(exitDx) : 0;
            int outZ = (outX == 0) ? Integer.signum(exitDz) : 0;
            int ex = sx + exitDx + outX;
            int ez = sz + exitDz + outZ;
            // Clear exit landing right outside the final step (strictly orthogonal)
            for (int k = 1; k <= 2; k++) {
                int lx = sx + exitDx + outX * k, lz = sz + exitDz + outZ * k;
                set(lx, botY, lz, Kind.PLANKS, 0, true);
                for (int h = 1; h <= 3; h++) set(lx, botY + h, lz, Kind.AIR, 0, true);
            }
            // Clear top entry landing right outside startCorner (both orthogonal directions)
            int eOutX = Integer.signum(entryDx), eOutZ = Integer.signum(entryDz);
            set(sx + entryDx + eOutX, topY, sz + entryDz, Kind.PLANKS, 0, false);
            set(sx + entryDx, topY, sz + entryDz + eOutZ, Kind.PLANKS, 0, false);
            for (int h = 1; h <= 3; h++) {
                set(sx + entryDx + eOutX, topY + h, sz + entryDz, Kind.AIR, 0, false);
                set(sx + entryDx, topY + h, sz + entryDz + eOutZ, Kind.AIR, 0, false);
            }
            // Carve a 2-block-wide perimeter bypass ring around the 5x5 shaft at both topY and botY
            // (skipping locked stair/core blocks) so a stair shaft can NEVER pinch off a 3-wide corridor!
            for (int bypassY : new int[]{topY, botY}) {
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        int m = Math.max(Math.abs(dx), Math.abs(dz));
                        if (m < 3 || m > 4) continue;
                        set(sx + dx, bypassY, sz + dz, Kind.PLANKS, 0, false);
                        for (int h = 1; h <= 3; h++) set(sx + dx, bypassY + h, sz + dz, Kind.AIR, 0, false);
                    }
                }
            }
            return new int[]{ex, ez};
        }

        // 6. Carve Lookout entrance tunnel + stair (when hasLookout) and Root Door tunnel (always)
        void carveEntrances() {
            if (lookout != null) {
                // Pick the corner of the entry spiral shaft closest to the lookout so the tunnel NEVER clips the 3x3 core!
                int ly = lookout.y;
                int lx = lookout.centerX, lz = lookout.centerZ;
                int tx = stairUpX[0], tz = stairUpZ[0];
                int startCorner = bestCornerToward(tx, tz, lx, lz);
                int entryX = tx + SPIRAL_RING[startCorner][0];
                int entryZ = tz + SPIRAL_RING[startCorner][1];

                // Carve horizontal tunnel FIRST (locking floor so floor 0 ceiling cannot overwrite it),
                // then stamp entry spiral shaft AFTER so the tunnel never plugs step 1 of the spiral!
                int steps = Math.max(1, (int) Math.ceil(Math.hypot(entryX - lx, entryZ - lz) * 1.5));
                for (int i = 0; i <= steps; i++) {
                    int px = (int) Math.round(lx + (entryX - lx) * (double) i / steps);
                    int pz = (int) Math.round(lz + (entryZ - lz) * (double) i / steps);
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            int bx = px + dx, bz = pz + dz;
                            if (Math.abs(bx - tx) <= 1 && Math.abs(bz - tz) <= 1) continue;
                            set(bx, ly, bz, Kind.PLANKS, 0, true);
                            for (int h = 1; h <= 3; h++) {
                                set(bx, ly + h, bz, Kind.AIR, 0, true);
                                opening.add(packPos(bx, ly + h, bz));
                            }
                        }
                    }
                }
                if (ly > floorY[0]) {
                    int[] exit = stampSpiralShaft(tx, tz, ly, floorY[0], Zone.DRY_HEART, startCorner);
                    connectAroundCore(0, exit[0], exit[1], tx, tz, floorY[0]);
                } else {
                    connectAroundCore(0, entryX, entryZ, tx, tz, floorY[0]);
                }
                startX = lx; startY = ly + 1; startZ = lz;
            } else {
                // Without lookout: player enters Root Door -> takes Core Lift -> arrives at floor 0 hub
                startX = coreLiftTopX; startY = coreLiftTopY; startZ = coreLiftTopZ;
            }

            // Root door at floor 6 (root hall, y = baseY): 100% FLUSH 1x2 Hidden Bark Jeb Door on EVERY tree!
            // Zero exterior tunnel, zero exterior planks, zero exterior lights: blends seamlessly into the outer trunk bark.
            // Pre-placed in CLOSED steady state (6 extended sticky pistons + 6 piston heads + powered ABBA repeaters + lit waxed copper bulb).
            int outDir = chooseRootDoorDir();
            int inDir = (outDir + 2) & 3;
            int plusSideDir = (outDir + 1) & 3;
            int minusSideDir = (outDir + 3) & 3;
            int y = floorY[ROOT_HALL_FLOOR];
            int cx = (int) Math.floor(centerX[ROOT_HALL_FLOOR]);
            int cz = (int) Math.floor(centerZ[ROOT_HALL_FLOOR]);
            int ux = DX[outDir], uz = DZ[outDir];
            int sideX = -uz, sideZ = ux; // matches DX[plusSideDir], DZ[plusSideDir]

            // Find the outermost bark face where both foot (y+1) and head (y+2) are inWood so the 1x2 door sits 100% FLUSH!
            int doorR = 18;
            while (doorR < 86 && inWood(cx + ux * (doorR + 1), y + 1, cz + uz * (doorR + 1))
                    && inWood(cx + ux * (doorR + 1), y + 2, cz + uz * (doorR + 1))) {
                doorR++;
            }
            int outerFootR = doorR;
            while (outerFootR < 88 && inWood(cx + ux * (outerFootR + 1), y + 1, cz + uz * (outerFootR + 1))) {
                outerFootR++;
            }

            int doorX = cx + ux * doorR, doorZ = cz + uz * doorR;

            // Helper lambda style via local loop: carve ONLY the INSIDE tunnel from Root Hall (rr=13) up to dr = -4 (doorR - 4)
            for (int rr = 13; rr <= doorR - 4; rr++) {
                for (int w = -1; w <= 1; w++) {
                    int px = cx + ux * rr + sideX * w, pz = cz + uz * rr + sideZ * w;
                    set(px, y, pz, Kind.PLANKS, 0, false);
                    for (int h = 1; h <= 3; h++) set(px, y + h, pz, Kind.AIR, 0, false);
                }
            }

            // 1) Seal the entire buried mechanism shell INSIDE the trunk with locked WALL_BARK so no redstone can ever leak or show.
            //    - Front/piston/bulkhead zone: dr in [-3..0], w in [-2..+5], h in [0..4] (at dr=0 only frame w in [-1..+1], h in [0..3] so curved outer bark stays natural!)
            for (int dr = -3; dr <= 0; dr++) {
                int wMin = (dr == 0) ? -2 : -6;
                int wMax = (dr == 0) ? 1 : 7;
                int hMax = (dr == 0) ? 2 : 5;
                for (int w = wMin; w <= wMax; w++) {
                    for (int h = -2; h <= hMax; h++) {
                        int px = doorX + ux * dr + sideX * w, pz = doorZ + uz * dr + sideZ * w;
                        if (dr == 0 && h < 0) continue;
                        if (dr == 0 && h == 0 && !inWood(px, y, pz)) continue;
                        if (dr == 0 && w == -2 && lookout != null) continue; // only frame w=-2 on dr=0 when outside button is present
                        if (dr < 0 && w >= -1 && w <= 1 && h == 0) {
                            set(px, y, pz, Kind.PLANKS, 0, true);
                        } else if (dr == 0 || inWood(px, y + h, pz) || (w >= -6 && w <= 7 && dr <= -1)) {
                            set(px, y + h, pz, Kind.WALL_BARK, 0, true);
                        }
                    }
                }
            }
            //    - Inward ABBA / Copper Bulb / roof-bridge / under-floor pocket shell: dr in [-11..-4]
            for (int dr = -11; dr <= -4; dr++) {
                for (int w = -6; w <= 7; w++) {
                    for (int h = -2; h <= 6; h++) {
                        // Never overwrite the inside tunnel corridor (dr <= -4, w in -1..1, h in 0..3)!
                        if (w >= -1 && w <= 1 && h >= 0 && h <= 3) continue;
                        // Only enclose the pockets actually used (right side w>=2, roof h>=4, under-floor h<=-1, left step)
                        boolean rightPocket = (w >= 2 && w <= 7 && h >= -2 && h <= 6);
                        boolean roofBridge = (dr >= -7 && dr <= -4 && w >= -3 && w <= 7 && h >= 4 && h <= 6);
                        boolean leftStep = (dr >= -5 && dr <= -4 && w >= -5 && w <= -2 && h >= 0 && h <= 3);
                        boolean underFloor = (dr >= -10 && h >= -2 && h <= 0 && w >= -6 && w <= 5);
                        if (!rightPocket && !roofBridge && !leftStep && !underFloor) continue;
                        int px = doorX + ux * dr + sideX * w, pz = doorZ + uz * dr + sideZ * w;
                        set(px, y + h, pz, Kind.WALL_BARK, 0, true);
                    }
                }
            }

            // 2) Inner 1x2 doorway frame at dr = -3, w = 0, h = 1..2 (connects straight to inside tunnel at dr = -4)
            set(doorX - ux * 3, y, doorZ - uz * 3, Kind.PLANKS, 0, true);
            set(doorX - ux * 3, y + 1, doorZ - uz * 3, Kind.AIR, 0, true);
            set(doorX - ux * 3, y + 2, doorZ - uz * 3, Kind.AIR, 0, true);

            // 3) 6-Piston 1x2 Flush Jeb Door (pre-placed CLOSED & 100% FLUSH with outer trunk bark at dr = 0!)
            //    - Flush bark blocks at dr=0, w=0, h=1..2
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, 0, 1, Kind.WALL_BARK, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, 0, 2, Kind.WALL_BARK, 0);
            //    - Front pistons (FP) at dr=-2, w=0 facing outDir (EXTENDED=true) + heads (FH) at dr=-1, w=0
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 0, 1, Kind.STICKY_PISTON, outDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 0, 2, Kind.STICKY_PISTON, outDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, 0, 1, Kind.PISTON_HEAD, outDir);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, 0, 2, Kind.PISTON_HEAD, outDir);
            //    - Side pistons (SP1 at dr=-2, SP2 at dr=-1), w=+2 facing minusSideDir (EXTENDED=true) + heads (SH1, SH2) at w=+1
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 2, 1, Kind.STICKY_PISTON, minusSideDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 2, 2, Kind.STICKY_PISTON, minusSideDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 1, 1, Kind.PISTON_HEAD, minusSideDir);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 1, 2, Kind.PISTON_HEAD, minusSideDir);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, 2, 1, Kind.STICKY_PISTON, minusSideDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, 2, 2, Kind.STICKY_PISTON, minusSideDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, 1, 1, Kind.PISTON_HEAD, minusSideDir);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, 1, 2, Kind.PISTON_HEAD, minusSideDir);

            // 4) SP1 & SP2 synchronized 1-tick output drivers (all 4 side pistons powered directly at 1-tick delay from S_side):
            //    Bottom SP1_bot & SP2_bot: S_side wire at w=+5,h=1 -> 1-tick repeater at w=+4,h=1 -> WALL_BARK at w=+3,h=1 -> SP_bot
            //    Top SP1_top & SP2_top: S_side wire at w=+4,h=3 -> WALL_BARK at w=+4,h=2 -> 1-tick repeater at w=+3,h=2 -> SP_top
            for (int dr : new int[]{-2, -1}) {
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 3, 1, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 4, 1, Kind.REPEATER, repeaterMeta(plusSideDir, 1, true));
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 5, 1, Kind.REDSTONE_WIRE, 15);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 5, 2, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 3, 2, Kind.REPEATER, repeaterMeta(plusSideDir, 1, true));
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 3, 3, Kind.AIR, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 4, 2, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 4, 3, Kind.REDSTONE_WIRE, 11);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 4, 4, Kind.AIR, 0);
            }
            //    S_side collector at dr=-3 (w=+4,+5,h=1) + 2-step climb to top SP wire at dr=-2..-1,w=+4,h=3
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, 4, 1, Kind.REDSTONE_WIRE, 15);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, 5, 1, Kind.REDSTONE_WIRE, 15);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, 5, 2, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, 6, 2, Kind.REDSTONE_WIRE, 14);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, 6, 3, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 6, 3, Kind.REDSTONE_WIRE, 13);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 6, 4, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 5, 3, Kind.REDSTONE_WIRE, 12);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 5, 4, Kind.AIR, 0);

            // 5) ABBA Gate + Waxed Copper Bulb T-Flip-Flop + Comparator (dr = -8..-4, w = +3..+6, h = 1):
            //    Waxed Copper Bulb LIT=true at (-8,+3,1) -> Comparator ON at (-8,+4,1) facing minusSideDir -> X bus at (-8,+5,1)
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 3, 1, Kind.COPPER_BULB_LIT, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 4, 1, Kind.COMPARATOR, minusSideDir | 4);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 4, 2, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 5, 1, Kind.REDSTONE_WIRE, 15);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -7, 5, 1, Kind.REDSTONE_WIRE, 14);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, 5, 1, Kind.REDSTONE_WIRE, 13);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -5, 5, 1, Kind.REDSTONE_WIRE, 12);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, 4, 1, Kind.REDSTONE_WIRE, 12);
            //    Branch A (1-tick diode): (-4,+5,1) facing inDir -> outputs +u into S_side (-3,+5,1) (ON at t=1, SP ON at t=2)
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, 5, 1, Kind.REPEATER, repeaterMeta(inDir, 1, true));
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, 5, 2, Kind.AIR, 0);
            //    Branch B (4+2 = 6 ticks): (-5,+4,1) 4-tick -> (-4,+4,1) 2-tick -> outputs +u into S_side (-3,+4,1) (OFF at t=6, SP OFF at t=7)
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -5, 4, 1, Kind.REPEATER, repeaterMeta(inDir, 4, true));
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -5, 4, 2, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, 4, 1, Kind.REPEATER, repeaterMeta(inDir, 2, true));
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, 4, 2, Kind.AIR, 0);

            // 6) X -> FP_top & FP_bot (total delay = 1 + 3 = 4 ticks: ON after SP settles at t=3, OFF 2 ticks before SP retracts at t=7!)
            //    Climb from X (-8,+5,1) up to roof bridge at dr=-6, h=5 -> 1-tick repeater at (-6,0,5) -> down left side to both 3-tick repeaters
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 5, 2, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 6, 2, Kind.REDSTONE_WIRE, 14);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -8, 6, 3, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -7, 6, 3, Kind.REDSTONE_WIRE, 13);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -7, 6, 4, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, 6, 4, Kind.REDSTONE_WIRE, 12);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, 6, 5, Kind.AIR, 0);
            for (int w = 5; w >= 1; w--) {
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, w, 5, Kind.REDSTONE_WIRE, 6 + w);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, w, 6, Kind.AIR, 0);
            }
            //    1-tick refresh repeater on tunnel roof at (-6, 0, 5) facing plusSideDir -> outputs -side at full power 15!
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, 0, 5, Kind.REPEATER, repeaterMeta(plusSideDir, 1, true));
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, 0, 6, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, -1, 5, Kind.REDSTONE_WIRE, 15);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -6, -2, 5, Kind.REDSTONE_WIRE, 14);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -5, -2, 5, Kind.REDSTONE_WIRE, 13);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, -2, 5, Kind.REDSTONE_WIRE, 12);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -2, 5, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -2, 4, Kind.REDSTONE_WIRE, 11);
            //    Split 1 -> FP_top: (-2,-2,3) -> 3-tick repeater at (-2,-1,3) facing minusSideDir -> WALL_BARK (-2,0,3) -> FP_top (-2,0,2)
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -2, 4, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -2, 3, Kind.REDSTONE_WIRE, 10);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -1, 3, Kind.REPEATER, repeaterMeta(minusSideDir, 3, true));
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -1, 4, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, 0, 3, Kind.WALL_BARK, 0);
            //    Split 2 -> FP_bot: (-3,-3,3) -> (-3,-4,2) -> (-4,-4,1) -> (-4,-3,1) -> (-3,-3,1) -> WALL_BARK (-2,-3,1) -> 3-tick repeater (-2,-2,1) -> WALL_BARK (-2,-1,1) -> FP_bot (-2,0,1)
            //    (WALL_BARK at (-2,-3,1) keeps X 100% isolated from the outside button wire at (-1,-3,0)!)
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -3, 4, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -3, 3, Kind.REDSTONE_WIRE, 10);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -4, 3, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -4, 2, Kind.REDSTONE_WIRE, 9);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, -4, 2, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, -4, 1, Kind.REDSTONE_WIRE, 8);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, -3, 2, Kind.AIR, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -4, -3, 1, Kind.REDSTONE_WIRE, 7);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -3, 2, Kind.WALL_BARK, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -3, -3, 1, Kind.REDSTONE_WIRE, 6);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -3, 1, Kind.WALL_BARK, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -2, 2, Kind.WALL_BARK, 0);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -2, 1, Kind.REPEATER, repeaterMeta(minusSideDir, 3, true));
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -2, -1, 1, Kind.WALL_BARK, 0);

            // 7) Inside STONE_BUTTON on EVERY tree (on the right wall of the inside tunnel at dr=-5, w=+1, h=2 facing minusSideDir)
            //    4-block straight isolated wire behind the wall at w=+3, h=2 directly onto top of Waxed Copper Bulb at (-8,+3,1)!
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -5, 1, 2, Kind.STONE_BUTTON, minusSideDir);
            setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -5, 2, 2, Kind.WALL_BARK, 0);
            for (int dr = -5; dr >= -8; dr--) {
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 3, 2, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, 3, 3, Kind.WALL_BARK, 0);
            }

            // 8) Clear any sloping root-toe wood directly blocking the 1x2 exit slot outside dr=0 (NEVER touch grass/planks/lights!)
            for (int rr = doorR + 1; rr <= outerFootR; rr++) {
                int px = cx + ux * rr, pz = cz + uz * rr;
                if (inWood(px, y + 1, pz)) set(px, y + 1, pz, Kind.AIR, 0, true);
                if (inWood(px, y + 2, pz)) set(px, y + 2, pz, Kind.AIR, 0, true);
            }

            // 9) Outside hidden DARK_OAK_BUTTON + subtle moss carpet clue ONLY when there is NO Canopy Walk!
            //    Mounted at (+1, -2, 2) on (0, -2, 2) so (-1, -1, 2) stays solid WALL_BARK — zero QC interference with D_top / FP_bot!
            if (lookout == null) {
                // Ensure the hidden button (+1, -2, 2) and approach space in front of it aren't buried inside a sloping root toe
                for (int rr = doorR + 1; rr <= outerFootR; rr++) {
                    int bx = cx + ux * rr - sideX * 2, bz = cz + uz * rr - sideZ * 2;
                    if (inWood(bx, y + 1, bz)) set(bx, y + 1, bz, Kind.AIR, 0, true);
                    if (inWood(bx, y + 2, bz)) set(bx, y + 2, bz, Kind.AIR, 0, true);
                }
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -2, 2, Kind.WALL_BARK, 0);
                // Keep outer bark face at dr=0 sealed in front of the descending wire pocket (-1, -3..-5) so zero redstone can ever peek through!
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -3, 1, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -3, 2, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -4, 0, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -4, 1, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -5, -1, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 0, -5, 0, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 1, -2, 2, Kind.WOOD_BUTTON, outDir);
                // Natural subtle clue: 1-2 moss carpets on the meadow ground right in front of the hidden button (no lights, no planks!)
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, 1, -2, 1, Kind.MOSS_CARPET, 0);
                int clue2X = doorX + ux * 2 - sideX, clue2Z = doorZ + uz * 2 - sideZ;
                if (!inWood(clue2X, y + 1, clue2Z) && get(clue2X, y + 1, clue2Z) == null) {
                    set(clue2X, y + 1, clue2Z, Kind.MOSS_CARPET, 0, true);
                }
                // Isolated under-floor wire from (0,-2,2) -> (-1,-2,2) -> (-1,-3,1) -> (-1,-4,0) -> (-1,-5,-1) -> (-9,-5,-1) -> (-9,-3,-1) -> R1(-9,-2,-1) -> Bulb(-8,+3,1)
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, -2, 2, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, -3, 2, Kind.AIR, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, -3, 1, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, -4, 1, Kind.AIR, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, -4, 0, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -1, -5, 0, Kind.AIR, 0);
                for (int dr = -1; dr >= -9; dr--) {
                    setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, dr, -5, -1, Kind.REDSTONE_WIRE, 0);
                }
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, -4, -1, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, -3, -1, Kind.REDSTONE_WIRE, 0);
                // 1-tick repeater at (-9,-2,-1) facing minusSideDir refreshes signal to 15 all the way to the Copper Bulb!
                // Keep wire strictly underground at h=-1 past tunnel floor (w=-1..+1) AND right wall (w=+2), then climb behind w>=+3!
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, -2, -1, Kind.REPEATER, repeaterMeta(minusSideDir, 1, false));
                for (int w = -1; w <= 4; w++) {
                    setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, w, -1, Kind.REDSTONE_WIRE, 0);
                }
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, 4, 0, Kind.AIR, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -10, 4, -1, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -10, 4, 0, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -10, 4, 1, Kind.AIR, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -10, 3, 0, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -10, 3, 1, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, 3, 0, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, 3, 1, Kind.REDSTONE_WIRE, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, 3, 2, Kind.WALL_BARK, 0);
                setFlush(doorX, doorZ, ux, uz, sideX, sideZ, y, -9, 4, 1, Kind.WALL_BARK, 0);
            }

            // Inside-only subtle shroomlight deep inside the tunnel (NEVER outside the bark!)
            for (int w : new int[]{-2, 2}) {
                int px = doorX - ux * 6 + sideX * w, pz = doorZ - uz * 6 + sideZ * w;
                if (w == -2 && inWood(px, y + 2, pz) && get(px, y + 2, pz) == null) {
                    set(px, y + 2, pz, Kind.SHROOMLIGHT, 0, true);
                }
            }

            rootDoorX = doorX; rootDoorY = y + 1; rootDoorZ = doorZ;
            rootDoorOutDir = outDir;
        }

        private void setFlush(int doorX, int doorZ, int ux, int uz, int sideX, int sideZ,
                int y, int dr, int w, int h, Kind kind, int meta) {
            set(doorX + ux * dr + sideX * w, y + h, doorZ + uz * dr + sideZ * w, kind, meta, true);
        }

        private static int repeaterMeta(int facing, int delay, boolean powered) {
            return (facing & 3) | (((delay - 1) & 3) << 2) | (powered ? 16 : 0);
        }

        /** The axis closest to a main approach that stays clear of the foot of the Canopy Walk. */
        int chooseRootDoorDir() {
            List<Double> wanted = !layout.approaches.isEmpty() ? layout.approaches : List.of(0.0);
            double entryAngle = lookout == null ? Double.NaN
                : Math.atan2(lookout.entryZ - layout.treeZ, lookout.entryX - layout.treeX);
            int best = DIR_S;
            double bestScore = -1e9;
            for (int dir = 0; dir < 4; dir++) {
                double a = Math.atan2(DZ[dir], DX[dir]);
                double off = Math.PI;
                for (double w : wanted) off = Math.min(off, Math.abs(wrapAngle(a - w)));
                double score = -off;
                if (lookout != null && Math.abs(wrapAngle(a - entryAngle)) < 0.8) score -= 10;
                // The lift column stands near the hall rim; never start the tunnel through it.
                double liftOff = Math.abs(wrapAngle(a - Math.atan2(rootLiftZ - layout.treeZ, rootLiftX - layout.treeX)));
                if (liftOff < 0.5) score -= 5;
                if (score > bestScore) {
                    bestScore = score;
                    best = dir;
                }
            }
            return best;
        }

        // 7. Carve Root Lift (Vault Hall -> Root Hall) and Core Lift (Root Hall -> Floor 0 hub)
        void carveLifts() {
            // Root lift: floor 9 (Vault Hall) up to floor 6 (Root Hall)
            stampWaterLift(rootLiftX, rootLiftZ, floorY[VAULT_HALL_FLOOR], floorY[ROOT_HALL_FLOOR], rootLiftDir);

            // Core lift: floor 6 (Root Hall) up to floor 0 (hub chamber connected to ring 0)
            if (hasCoreLift) {
                // Small hub chamber around coreLift on floor 0 + radial connector to ring 0
                int y0 = floorY[0];
                carveCylinder(coreLiftX + 0.5, coreLiftZ + 0.5, y0, 4.2, CORRIDOR_H);
                Cell nearest = nearestCell(floorCells[0], coreLiftX, coreLiftZ);
                if (nearest != null) {
                    coreLiftDir = cardinalToward(coreLiftX, coreLiftZ, nearest.cx, nearest.cz);
                    // Lead out from the gate side, so the lift casing can never cut the passage.
                    int tx = coreLiftX + DX[coreLiftDir] * 3, tz = coreLiftZ + DZ[coreLiftDir] * 3;
                    carveLine(coreLiftX, coreLiftZ, tx, tz, y0, 1, CORRIDOR_H);
                    Cell from = nearestCell(floorCells[0], tx, tz);
                    carveLine(tx, tz, from.cx, from.cz, y0, 1, CORRIDOR_H);
                }
                stampWaterLift(coreLiftX, coreLiftZ, floorY[ROOT_HALL_FLOOR], y0, coreLiftDir);
                coreLiftTopX = coreLiftX + DX[coreLiftDir] * 2;
                coreLiftTopY = y0 + 1;
                coreLiftTopZ = coreLiftZ + DZ[coreLiftDir] * 2;
                startX = coreLiftTopX; startY = coreLiftTopY; startZ = coreLiftTopZ;
            }
        }

        void stampWaterLift(int lx, int lz, int botY, int topY, int doorDir) {
            // 3x3 solid casing around (lx, lz) from botY to topY + 3 so water can NEVER leak
            for (int y = botY; y <= topY + 3; y++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        boolean corner = (dx != 0 && dz != 0);
                        Kind wall = corner ? Kind.WALL_BARK : Kind.GLASS;
                        set(lx + dx, y, lz + dz, wall, 0, true);
                    }
                }
            }
            // Soul sand at botY (level with bottom hall floor) + bubble column from botY+1 to topY (flush with top hall floor!)
            set(lx, botY, lz, Kind.SOUL_SAND, 0, true);
            soulSand.add(new int[]{lx, botY, lz});
            for (int y = botY + 1; y <= topY; y++) {
                set(lx, y, lz, Kind.BUBBLE_COLUMN, 0, true);
            }
            // Open air above topY so the bubble column pops the player effortlessly onto the top floor!
            set(lx, topY + 1, lz, Kind.AIR, 0, true);
            set(lx, topY + 2, lz, Kind.AIR, 0, true);
            set(lx, topY + 3, lz, Kind.AIR, 0, true);
            // Roof cap above topY+3
            set(lx, topY + 4, lz, Kind.WALL_BARK, 0, true);

            // Bottom entrance: open fence gates (block water 100% while allowing seamless walk-in!)
            // Top exit: wide open AIR (water stops flush at topY surrounded by solid floor, zero spill!)
            int gx = lx + DX[doorDir], gz = lz + DZ[doorDir];
            set(gx, botY + 1, gz, Kind.FENCE_GATE, doorDir, true);
            set(gx, botY + 2, gz, Kind.FENCE_GATE, doorDir, true);
            set(gx, topY, gz, Kind.PLANKS, 0, true);
            set(gx, topY + 1, gz, Kind.AIR, 0, true);
            set(gx, topY + 2, gz, Kind.AIR, 0, true);
            set(gx, topY + 3, gz, Kind.AIR, 0, true);
            flammableSpots.add(new int[]{gx, botY + 1, gz});

            // Clear 2-block landing right outside both fence gates
            for (int k = 2; k <= 3; k++) {
                int ox = lx + DX[doorDir] * k, oz = lz + DZ[doorDir] * k;
                set(ox, botY, oz, Kind.PLANKS, 0, true);
                for (int h = 1; h <= 3; h++) set(ox, botY + h, oz, Kind.AIR, 0, true);
                set(ox, topY, oz, Kind.PLANKS, 0, true);
                for (int h = 1; h <= 3; h++) set(ox, topY + h, oz, Kind.AIR, 0, true);
            }
        }

        // 8. Place Vault, Trial Spawners (8 fight rooms + 2 vault guards), 3 Key Chests, 3 Secret Rooms, 15 Common Chests, Lectern, Decorations
        void placeLootAndFeatures() {
            // Vault at center of Vault Hall
            set(vaultX, vaultY, vaultZ, Kind.VAULT, DIR_S, true);
            features.add(new FeaturePoint(vaultX, vaultY, vaultZ, Kind.VAULT, DIR_S, Zone.VAULT_HALL));

            // 2 Vault Hall guardians positioned away from stair arrival
            int vy = floorY[VAULT_HALL_FLOOR];
            double stairAng = hasStairUp[VAULT_HALL_FLOOR]
                ? Math.atan2(stairUpZ[VAULT_HALL_FLOOR] - centerZ[VAULT_HALL_FLOOR], stairUpX[VAULT_HALL_FLOOR] - centerX[VAULT_HALL_FLOOR])
                : 0.0;
            for (int s : new int[]{-1, 1}) {
                double a = stairAng + Math.PI + s * 0.65;
                int sx = (int) Math.round(centerX[VAULT_HALL_FLOOR] + 7.5 * Math.cos(a));
                int sz = (int) Math.round(centerZ[VAULT_HALL_FLOOR] + 7.5 * Math.sin(a));
                set(sx, vy + 1, sz, Kind.SPAWNER_VAULT, 0, true);
                features.add(new FeaturePoint(sx, vy + 1, sz, Kind.SPAWNER_VAULT, 0, Zone.VAULT_HALL));
            }

            // Root Hall lectern with Heartwood journal (away from core lift)
            int ry = floorY[ROOT_HALL_FLOOR];
            int lecX = (int) Math.floor(centerX[ROOT_HALL_FLOOR]) + (hasCoreLift ? 4 : 0);
            int lecZ = (int) Math.floor(centerZ[ROOT_HALL_FLOOR]);
            set(lecX, ry + 1, lecZ, Kind.LECTERN, DIR_S, true);
            features.add(new FeaturePoint(lecX, ry + 1, lecZ, Kind.LECTERN, DIR_S, Zone.ROOT_HALL));
            flammableSpots.add(new int[]{lecX, ry + 1, lecZ});

            // 8 Fight Room Trial Spawners
            for (int f = 0; f < FLOORS; f++) {
                if (!hasFight[f]) continue;
                Zone z = zoneOf(f);
                Kind spawner = (z == Zone.DRY_HEART) ? Kind.SPAWNER_DRY : (z == Zone.SAP) ? Kind.SPAWNER_SAP : Kind.SPAWNER_SUBROOT;
                int sy = floorY[f] + 1;
                set(fightX[f], sy, fightZ[f], spawner, 0, true);
                features.add(new FeaturePoint(fightX[f], sy, fightZ[f], spawner, 0, z));
            }

            // Per-zone loot: 1 Key Chest, 1 Secret Room (mangrove_roots curtain + moss_carpet clue + secret chest), 5 Common Chests
            int[][] zoneFloors = {{0, 1, 2}, {3, 4, 5}, {7, 8}};
            Zone[] zones = {Zone.DRY_HEART, Zone.SAP, Zone.SUBROOT};
            for (int zi = 0; zi < 3; zi++) {
                Zone z = zones[zi];
                List<int[]> deadEnds = new ArrayList<>();   // [floor, cellId, priority]
                List<int[]> fallbacks = new ArrayList<>();
                for (int f : zoneFloors[zi]) {
                    for (Cell c : floorCells[f]) {
                        if (c.isStairUp || c.isStairDown || c.isStairLink || c.inFightRoom) continue;
                        if (hasStairUp[f] && Math.hypot(c.cx - stairUpX[f], c.cz - stairUpZ[f]) < 5.5) continue;
                        if (hasStairDown[f] && Math.hypot(c.cx - stairDownX[f], c.cz - stairDownZ[f]) < 5.5) continue;
                        if (c.neighbors.size() == 1) {
                            deadEnds.add(new int[]{f, c.id});
                        } else {
                            fallbacks.add(new int[]{f, c.id});
                        }
                    }
                }
                shuffle(deadEnds, rng);
                shuffle(fallbacks, rng);
                List<int[]> pool = new ArrayList<>(deadEnds);
                pool.addAll(fallbacks);

                // 1) Key Chest (guaranteed on main walkable network, NEVER inside a secret room)
                int cursor = 0;
                if (cursor < pool.size()) {
                    int[] pick = pool.get(cursor++);
                    Cell c = floorCells[pick[0]].get(pick[1]);
                    int cy = floorY[pick[0]] + 1;
                    int facing = cardinalToward(c.cx, c.cz, (int) Math.floor(centerX[pick[0]]), (int) Math.floor(centerZ[pick[0]]));
                    set(c.cx, cy, c.cz, Kind.CHEST_KEY, facing, true);
                    features.add(new FeaturePoint(c.cx, cy, c.cz, Kind.CHEST_KEY, facing, z));
                }

                // 2) Secret room: a dead end whose only doorway a root curtain can seal. Every candidate is walked
                // afterwards; one that can still be reached around the curtain is undone and the next one tried.
                boolean placedSecret = false;
                for (int attempt = 0; attempt < 2 && !placedSecret; attempt++) {
                    for (int i = cursor; i < pool.size() && !placedSecret; i++) {
                        int[] pick = pool.get(i);
                        int f = pick[0];
                        Cell c = floorCells[f].get(pick[1]);
                        Edge way = onlyLink(f, c.id);
                        if (way == null || Double.isNaN(way.angle)) continue;
                        int fy = floorY[f];
                        List<int[]> plug = curtain(f, way);
                        // The first pass also keeps clear of the other flammable things.
                        if (plug.isEmpty() || attempt == 0 && !canPlaceFlammable(plug.get(0)[0], fy + 1, plug.get(0)[2])) continue;
                        Set<Long> reached = walkFloor(f);
                        if (!nearReached(reached, c.cx, c.cz)) continue;   // a room nobody could enter even with the curtain gone
                        int before = reached.size();
                        for (int[] p : plug) set(p[0], p[1], p[2], Kind.MANGROVE_ROOTS, 0, false);
                        Set<Long> after = walkFloor(f);
                        // Sealed means the chest is out of reach, and nothing but the little room behind the curtain went with it.
                        if (nearReached(after, c.cx, c.cz) || before - after.size() > SECRET_ROOM_MAX) {
                            for (int[] p : plug) set(p[0], p[1], p[2], Kind.AIR, 0, false);
                            continue;
                        }
                        // Settled: lock it, so the lighting pass cannot put a lamp in the curtain.
                        for (int[] p : plug) set(p[0], p[1], p[2], Kind.MANGROVE_ROOTS, 0, true);
                        int dirOut = cardinalToward(c.cx, c.cz, floorCells[f].get(way.a == c.id ? way.b : way.a).cx,
                            floorCells[f].get(way.a == c.id ? way.b : way.a).cz);
                        set(c.cx, fy + 1, c.cz, Kind.CHEST_SECRET, dirOut | (zi << 2), true);
                        features.add(new FeaturePoint(c.cx, fy + 1, c.cz, Kind.CHEST_SECRET, dirOut, z));
                        secretCurtainCenters.add(new int[]{plug.get(0)[0], fy + 1, plug.get(0)[2]});
                        // Moss carpet on the outside of the curtain is the clue.
                        for (int[] p : plug) {
                            int ox = p[0] + DX[dirOut], oz = p[2] + DZ[dirOut];
                            if (p[1] == fy + 1 && get(ox, fy + 1, oz) == Kind.AIR && get(ox, fy, oz) == Kind.PLANKS) {
                                set(ox, fy + 1, oz, Kind.MOSS_CARPET, 0, true);
                            }
                        }
                        flammableSpots.add(new int[]{plug.get(0)[0], fy + 1, plug.get(0)[2]});
                        c.isSecret = true;
                        pool.remove(i);
                        placedSecret = true;
                    }
                }

                // 3) 5 Common Chests
                int placedCommon = 0;
                while (placedCommon < 5 && cursor < pool.size()) {
                    int[] pick = pool.get(cursor++);
                    Cell c = floorCells[pick[0]].get(pick[1]);
                    if (c.isSecret) continue;
                    int fy = floorY[pick[0]];
                    if (get(c.cx, fy + 1, c.cz) != Kind.AIR) continue;
                    int facing = cardinalToward(c.cx, c.cz, (int) Math.floor(centerX[pick[0]]), (int) Math.floor(centerZ[pick[0]]));
                    set(c.cx, fy + 1, c.cz, Kind.CHEST_COMMON, facing, true);
                    features.add(new FeaturePoint(c.cx, fy + 1, c.cz, Kind.CHEST_COMMON, facing, z));
                    placedCommon++;
                }
            }

            // Fire-safe zone decorations (cobwebs, barrels, spaced bookshelves in DRY_HEART; spaced hanging_roots in SUBROOT)
            for (int f = 0; f < FLOORS; f++) {
                Zone z = zoneOf(f);
                if (z != Zone.DRY_HEART && z != Zone.SUBROOT) continue;
                int fy = floorY[f];
                for (Cell c : floorCells[f]) {
                    if (c.isStairUp || c.isStairDown || c.isStairLink || c.inFightRoom || c.isSecret) continue;
                    double roll = rng.nextDouble();
                    if (z == Zone.DRY_HEART) {
                        if (roll < 0.25 && get(c.cx, fy + CORRIDOR_H, c.cz) == Kind.AIR) {
                            set(c.cx, fy + CORRIDOR_H, c.cz, Kind.COBWEB); // ceiling cobweb, non-flammable
                        } else if (roll < 0.45 && get(c.cx + 1, fy + 1, c.cz) == Kind.AIR) {
                            set(c.cx + 1, fy + 1, c.cz, Kind.BARREL); // barrel, non-flammable
                        } else if (roll < 0.60 && get(c.cx + 1, fy + 1, c.cz) == Kind.AIR && canPlaceFlammable(c.cx + 1, fy + 1, c.cz)) {
                            set(c.cx + 1, fy + 1, c.cz, Kind.BOOKSHELF);
                            flammableSpots.add(new int[]{c.cx + 1, fy + 1, c.cz});
                        }
                    } else if (z == Zone.SUBROOT) {
                        if (roll < 0.30 && get(c.cx, fy + CORRIDOR_H, c.cz) == Kind.AIR && canPlaceFlammable(c.cx, fy + CORRIDOR_H, c.cz)) {
                            set(c.cx, fy + CORRIDOR_H, c.cz, Kind.HANGING_ROOTS);
                            flammableSpots.add(new int[]{c.cx, fy + CORRIDOR_H, c.cz});
                        }
                    }
                }
            }
        }

        /** The single doorway of a dead-end cell, or null when the cell has none or several. */
        Edge onlyLink(int f, int cell) {
            Edge found = null;
            for (Edge e : floorLinks[f]) {
                if (e.a != cell && e.b != cell) continue;
                if (found != null) return null;
                found = e;
            }
            return found;
        }

        /** The open blocks of a doorway, two blocks deep: what the root curtain fills. */
        List<int[]> curtain(int f, Edge way) {
            Cell a = floorCells[f].get(way.a), b = floorCells[f].get(way.b);
            double ux = Math.cos(way.angle), uz = Math.sin(way.angle);
            int fy = floorY[f];
            double mid = (a.r + b.r) / 2.0;
            double px = centerX[f] + (way.radial ? mid : a.r) * ux, pz = centerZ[f] + (way.radial ? mid : a.r) * uz;
            List<int[]> out = new ArrayList<>();
            for (int x = (int) Math.floor(px) - 3; x <= (int) Math.floor(px) + 3; x++) {
                for (int z = (int) Math.floor(pz) - 3; z <= (int) Math.floor(pz) + 3; z++) {
                    double dx = x + 0.5 - centerX[f], dz = z + 0.5 - centerZ[f];
                    double along = dx * ux + dz * uz, across = -dx * uz + dz * ux;
                    boolean inside = way.radial
                        ? Math.abs(along - mid) <= 1.0 && Math.abs(across) <= CORRIDOR_HALF_W + 1.0
                        : Math.abs(across) <= 1.0 && Math.abs(Math.hypot(dx, dz) - a.r) <= CORRIDOR_HALF_W + 1.0 && along > 0;
                    if (!inside) continue;
                    for (int h = 1; h <= CORRIDOR_H; h++) {
                        if (get(x, fy + h, z) == Kind.AIR && (lockGrid[idx(x, fy + h, z)] & 1) == 0) out.add(new int[]{x, fy + h, z});
                    }
                }
            }
            return out;
        }

        /** Most foot positions a curtain may cut off: one cell of a ring. */
        static final int SECRET_ROOM_MAX = 70;

        /** Every foot position of floor f that can be walked to from where the player arrives on it. */
        Set<Long> walkFloor(int f) {
            int y = floorY[f] + 1;
            List<int[]> from = new ArrayList<>();
            if (hasStairUp[f]) from.add(new int[]{stairUpX[f], stairUpZ[f]});
            else if (f == 0 && hasCoreLift) from.add(new int[]{coreLiftTopX, coreLiftTopZ});
            else if (hasStairDown[f]) from.add(new int[]{stairDownX[f], stairDownZ[f]});
            ArrayDeque<int[]> q = new ArrayDeque<>();
            Set<Long> seen = new HashSet<>();
            // Start from every open block around the way in.
            for (int[] s : from) {
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        if (standable(s[0] + dx, y, s[1] + dz) && seen.add(pairKey2(s[0] + dx, s[1] + dz))) q.add(new int[]{s[0] + dx, s[1] + dz});
                    }
                }
            }
            while (!q.isEmpty()) {
                int[] p = q.poll();
                for (int d = 0; d < 4; d++) {
                    int nx = p[0] + DX[d], nz = p[1] + DZ[d];
                    if (standable(nx, y, nz) && seen.add(pairKey2(nx, nz))) q.add(new int[]{nx, nz});
                }
            }
            return seen;
        }

        private static boolean nearReached(Set<Long> reached, int x, int z) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) <= 1 && reached.contains(pairKey2(x + dx, z + dz))) return true;
                }
            }
            return false;
        }

        private static long pairKey2(int x, int z) {
            return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        }

        private boolean standable(int x, int y, int z) {
            Kind feet = get(x, y, z), head = get(x, y + 1, z), floor = get(x, y - 1, z);
            return floor != null && isWalkableSupport(floor) && (feet == Kind.AIR || feet == Kind.MOSS_CARPET || feet == Kind.COBWEB)
                && (head == Kind.AIR || head == Kind.COBWEB || head == Kind.HANGING_ROOTS);
        }

        boolean canPlaceFlammable(int x, int y, int z) {
            for (int[] p : flammableSpots) {
                int hDist = Math.max(Math.abs(x - p[0]), Math.abs(z - p[2]));
                int vDist = Math.abs(y - p[1]);
                if (hDist < FLAMMABLE_H_GAP && vDist < FLAMMABLE_V_GAP) return false;
            }
            return true;
        }

        /** The last stretch before each stair down has a green light in the floor every third block. */
        void placeGuideLights() {
            for (int f = 0; f < FLOORS; f++) {
                if (f == ROOT_HALL_FLOOR || f == VAULT_HALL_FLOOR || !hasStairDown[f]) continue;
                boolean byLift = f == 0 && hasCoreLift;
                if (!byLift && !hasStairUp[f]) continue;
                int inX = byLift ? coreLiftTopX : stairUpX[f], inZ = byLift ? coreLiftTopZ : stairUpZ[f];
                int y = floorY[f] + 1;
                // Walk outward from the stair down; the first block found beside the way in closes the path.
                Map<Long, int[]> parent = new HashMap<>();
                ArrayDeque<int[]> q = new ArrayDeque<>();
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        int x = stairDownX[f] + dx, z = stairDownZ[f] + dz;
                        if (standable(x, y, z) && !parent.containsKey(pairKey2(x, z))) {
                            parent.put(pairKey2(x, z), null);
                            q.add(new int[]{x, z});
                        }
                    }
                }
                int[] end = null;
                while (!q.isEmpty() && end == null) {
                    int[] p = q.poll();
                    if (Math.abs(p[0] - inX) <= 4 && Math.abs(p[1] - inZ) <= 4) {
                        end = p;
                        break;
                    }
                    for (int d = 0; d < 4; d++) {
                        int nx = p[0] + DX[d], nz = p[1] + DZ[d];
                        if (standable(nx, y, nz) && !parent.containsKey(pairKey2(nx, nz))) {
                            parent.put(pairKey2(nx, nz), p);
                            q.add(new int[]{nx, nz});
                        }
                    }
                }
                List<int[]> path = new ArrayList<>();
                for (int[] p = end; p != null; p = parent.get(pairKey2(p[0], p[1]))) path.add(p);
                // path runs from the stair up to the stair down; only its last twelve blocks are lit
                boolean lit = false;
                for (int i = path.size() - 1, step = 0; i >= 0 && step <= 12; i--, step++) {
                    int[] p = path.get(i);
                    if (step % 3 != 2 || get(p[0], floorY[f], p[1]) != Kind.PLANKS) continue;
                    set(p[0], floorY[f], p[1], Kind.GUIDE_LIGHT, 0, true);
                    lit = true;
                }
                // Stairs only a step or two from the way in still get their marker.
                for (int i = 0; i < path.size() && !lit; i++) {
                    int[] p = path.get(i);
                    if (get(p[0], floorY[f], p[1]) != Kind.PLANKS) continue;
                    set(p[0], floorY[f], p[1], Kind.GUIDE_LIGHT, 0, true);
                    lit = true;
                }
            }
        }

        // 9. Skin 1-block wall around all carved interior air according to zone
        void skinWalls() {
            // Collect positions to skin without cascading onto newly skinned blocks
            List<int[]> toSkin = new ArrayList<>(32768);
            int[] dxs = {1, -1, 0, 0, 0, 0};
            int[] dys = {0, 0, 1, -1, 0, 0};
            int[] dzs = {0, 0, 0, 0, 1, -1};
            for (int y = Math.max(oy + 1, minY); y <= Math.min(oy + sy - 2, maxY); y++) {
                for (int z = Math.max(oz + 1, minZ); z <= Math.min(oz + sz - 2, maxZ); z++) {
                    for (int x = Math.max(ox + 1, minX); x <= Math.min(ox + sx - 2, maxX); x++) {
                        Kind k = get(x, y, z);
                        if (k == null || !isOpenInterior(k)) continue;
                        for (int d = 0; d < 6; d++) {
                            int nx = x + dxs[d], ny = y + dys[d], nz = z + dzs[d];
                            if (get(nx, ny, nz) == null && inWood(nx, ny, nz)) {
                                // Only skin solid interior wall blocks (require >= 3 inWood neighbors so outer bark slivers never float)
                                int woodNbs = 0;
                                for (int k2 = 0; k2 < 6; k2++) {
                                    if (inWood(nx + dxs[k2], ny + dys[k2], nz + dzs[k2])) woodNbs++;
                                }
                                if (woodNbs >= 3) toSkin.add(new int[]{nx, ny, nz});
                            }
                        }
                    }
                }
            }
            for (int[] p : toSkin) {
                if (get(p[0], p[1], p[2]) != null) continue;
                int y = p[1];
                Kind wall;
                if (y >= floorY[5]) {
                    wall = Kind.WALL_STRIPPED;
                } else {
                    long h = Noise.hash(tree.seed + 911, p[0] * 31 + y, p[2]);
                    wall = (Noise.unit(h) < 0.22) ? Kind.WALL_MOSS : Kind.WALL_BARK;
                }
                set(p[0], p[1], p[2], wall);
            }
        }

        boolean isOpenInterior(Kind k) {
            return k == Kind.AIR || k == Kind.MOSS_CARPET || k == Kind.COBWEB || k == Kind.HANGING_ROOTS
                || k == Kind.STONE_BUTTON || k == Kind.WOOD_BUTTON || k == Kind.BANNER || k == Kind.FENCE_GATE || k == Kind.BUBBLE_COLUMN;
        }

        boolean isLightSource(Kind k) {
            return k == Kind.SHROOMLIGHT || k == Kind.FROGLIGHT || k == Kind.GUIDE_LIGHT;
        }

        boolean isLightTransparent(Kind k) {
            return k == Kind.AIR || k == Kind.BUBBLE_COLUMN || k == Kind.FENCE_GATE || k == Kind.MOSS_CARPET
                || k == Kind.COBWEB || k == Kind.HANGING_ROOTS || k == Kind.STONE_BUTTON || k == Kind.WOOD_BUTTON || k == Kind.BANNER
                || k == Kind.STAIRS || k == Kind.GLASS
                || k == Kind.IRON_DOOR_LOWER || k == Kind.IRON_DOOR_UPPER
                || k == Kind.WOOD_DOOR_LOWER || k == Kind.WOOD_DOOR_UPPER
                || k == Kind.CHEST_KEY || k == Kind.CHEST_COMMON || k == Kind.CHEST_SECRET
                || k == Kind.LECTERN || k == Kind.VAULT
                || k == Kind.SPAWNER_DRY || k == Kind.SPAWNER_SAP || k == Kind.SPAWNER_SUBROOT || k == Kind.SPAWNER_VAULT;
        }

        boolean isWalkableSupport(Kind k) {
            return k == Kind.PLANKS || k == Kind.STAIRS || k == Kind.PLINTH_STONE || k == Kind.SOUL_SAND || k == Kind.GUIDE_LIGHT;
        }

        // 10. S2 Lighting Pass: place zone lights + exact 3D BFS light propagation until 0 standing positions are dark
        void applyLightingPass() {
            // Seed initial zone lights along corridors, halls, and fight rooms
            for (int f = 0; f < FLOORS; f++) {
                int fy = floorY[f];
                Zone z = zoneOf(f);
                Kind light = (z == Zone.SAP) ? Kind.FROGLIGHT : Kind.SHROOMLIGHT;
                if (f == ROOT_HALL_FLOOR || f == VAULT_HALL_FLOOR) {
                    int h = (f == ROOT_HALL_FLOOR) ? ROOT_HALL_H : VAULT_HALL_H;
                    for (int k = 0; k < 8; k++) {
                        double a = 2 * Math.PI * k / 8.0;
                        int lx = (int) Math.round(centerX[f] + 10.0 * Math.cos(a));
                        int lz = (int) Math.round(centerZ[f] + 10.0 * Math.sin(a));
                        if (get(lx, fy + h + 1, lz) != Kind.AIR) set(lx, fy + h + 1, lz, light);
                    }
                    set((int) Math.floor(centerX[f]), fy + h + 1, (int) Math.floor(centerZ[f]), light);
                } else {
                    for (Cell c : floorCells[f]) {
                        if (z == Zone.SAP) {
                            // Wall ochre froglight ribbon at y+2..y+3 on outer/inner wall
                            placeNearestWallLight(c.cx, fy + 2, c.cz, Kind.FROGLIGHT);
                        } else {
                            // Ceiling shroomlight at y+5
                            if (get(c.cx, fy + CORRIDOR_H + 1, c.cz) != Kind.AIR) {
                                set(c.cx, fy + CORRIDOR_H + 1, c.cz, Kind.SHROOMLIGHT);
                            }
                        }
                    }
                    if (hasFight[f]) {
                        set(fightX[f], fy + FIGHT_H + 1, fightZ[f], light);
                    }
                }
            }

            // Exact 3D BFS block-light propagation over the dense grid
            byte[] lightGrid = new byte[sx * sy * sz];
            int[] queue = new int[262144];
            int qHead = 0, qTail = 0;

            for (int y = Math.max(oy, minY); y <= Math.min(oy + sy - 1, maxY); y++) {
                for (int z = Math.max(oz, minZ); z <= Math.min(oz + sz - 1, maxZ); z++) {
                    for (int x = Math.max(ox, minX); x <= Math.min(ox + sx - 1, maxX); x++) {
                        Kind k = get(x, y, z);
                        if (k != null && isLightSource(k)) {
                            int i = idx(x, y, z);
                            lightGrid[i] = 15;
                            if (qTail < queue.length) queue[qTail++] = i;
                        }
                    }
                }
            }
            propagateLight(lightGrid, queue, qHead, qTail);

            // Scan every standing position: if light == 0, inject a zone light in adjacent ceiling/wall and propagate
            int[] dirs6 = {1, -1, sx, -sx, sx * sz, -sx * sz};
            for (int y = Math.max(oy + 1, minY + 1); y <= Math.min(oy + sy - 3, maxY - 1); y++) {
                for (int z = Math.max(oz + 1, minZ + 1); z <= Math.min(oz + sz - 2, maxZ - 1); z++) {
                    for (int x = Math.max(ox + 1, minX + 1); x <= Math.min(ox + sx - 2, maxX - 1); x++) {
                        Kind feet = get(x, y, z);
                        if (feet == null || !isOpenInterior(feet)) continue;
                        // Skip outdoor positions (on lookout platform or outside root door): they have natural sky light!
                        if (!inWood(x, y, z)) continue;
                        Kind below = get(x, y - 1, z);
                        if (below == null || !isWalkableSupport(below)) continue;
                        int i = idx(x, y, z);
                        if (lightGrid[i] > 0) continue;

                        // Place light on the first SOLID ceiling block above clear air, or adjacent solid wall, or floor (never floating in air!)
                        Kind lightKind = (y >= floorY[5] && y < floorY[2]) ? Kind.FROGLIGHT : Kind.SHROOMLIGHT;
                        int placedIdx = -1;
                        // 1) Walk straight up through transparent air until the first solid ceiling block inside wood
                        for (int dy = 1; dy <= 5; dy++) {
                            Kind above = get(x, y + dy, z);
                            if (above == null || !isLightTransparent(above)) {
                                if (dy >= 2 && inWood(x, y + dy, z) && (lockGrid[idx(x, y + dy, z)] & 1) == 0) {
                                    set(x, y + dy, z, lightKind);
                                    placedIdx = idx(x, y + dy, z);
                                }
                                break;
                            }
                        }
                        // 2) Try horizontal adjacent solid wall at y or y+1 (directly illuminates feet/head!)
                        if (placedIdx < 0) {
                            for (int d = 0; d < 4 && placedIdx < 0; d++) {
                                int wx = x + DX[d], wz = z + DZ[d];
                                for (int wy : new int[]{y + 1, y}) {
                                    Kind wk = get(wx, wy, wz);
                                    if (wk != null && !isLightTransparent(wk) && inWood(wx, wy, wz) && (lockGrid[idx(wx, wy, wz)] & 1) == 0) {
                                        set(wx, wy, wz, lightKind);
                                        placedIdx = idx(wx, wy, wz);
                                        break;
                                    }
                                }
                            }
                        }
                        // 3) Guaranteed non-floating fallback: embed light directly in the floor block (y-1)
                        if (placedIdx < 0) {
                            set(x, y - 1, z, lightKind, 0, true);
                            placedIdx = idx(x, y - 1, z);
                        }
                        lightGrid[placedIdx] = 15;
                        queue[0] = placedIdx;
                        propagateLight(lightGrid, queue, 0, 1);
                        if (lightGrid[i] == 0) {
                            set(x, y - 1, z, lightKind, 0, true);
                            int fIdx = idx(x, y - 1, z);
                            lightGrid[fIdx] = 15;
                            queue[0] = fIdx;
                            propagateLight(lightGrid, queue, 0, 1);
                        }
                    }
                }
            }

            // Final verification count of dark indoor standing positions
            int dark = 0;
            for (int y = Math.max(oy + 1, minY + 1); y <= Math.min(oy + sy - 3, maxY - 1); y++) {
                for (int z = Math.max(oz + 1, minZ + 1); z <= Math.min(oz + sz - 2, maxZ - 1); z++) {
                    for (int x = Math.max(ox + 1, minX + 1); x <= Math.min(ox + sx - 2, maxX - 1); x++) {
                        Kind feet = get(x, y, z);
                        if (feet == null || !isOpenInterior(feet)) continue;
                        if (!inWood(x, y, z)) continue;
                        Kind below = get(x, y - 1, z);
                        if (below == null || !isWalkableSupport(below)) continue;
                        if (lightGrid[idx(x, y, z)] == 0) dark++;
                    }
                }
            }
            this.darkCount = dark;
        }

        void placeNearestWallLight(int x, int y, int z, Kind light) {
            for (int r = 1; r <= 3; r++) {
                for (int d = 0; d < 4; d++) {
                    int wx = x + DX[d] * r, wz = z + DZ[d] * r;
                    Kind k = get(wx, y, wz);
                    if (k == null && inWood(wx, y, wz)) {
                        set(wx, y, wz, light);
                        return;
                    }
                }
            }
            if (get(x, y + 3, z) != Kind.AIR) set(x, y + 3, z, light);
        }

        void propagateLight(byte[] lightGrid, int[] queue, int qHead, int qTail) {
            int layer = sx * sz;
            while (qHead != qTail) {
                int cur = queue[qHead++];
                if (qHead == queue.length) qHead = 0;
                int lv = lightGrid[cur] & 0xFF;
                if (lv <= 1) continue;
                int nextLv = lv - 1;
                int rem = cur % layer;
                int cy = cur / layer;
                int cz = rem / sx;
                int cx = rem % sx;

                // 6 neighbors
                if (cx + 1 < sx) qTail = trySpread(cur + 1, nextLv, lightGrid, queue, qTail);
                if (cx - 1 >= 0) qTail = trySpread(cur - 1, nextLv, lightGrid, queue, qTail);
                if (cz + 1 < sz) qTail = trySpread(cur + sx, nextLv, lightGrid, queue, qTail);
                if (cz - 1 >= 0) qTail = trySpread(cur - sx, nextLv, lightGrid, queue, qTail);
                if (cy + 1 < sy) qTail = trySpread(cur + layer, nextLv, lightGrid, queue, qTail);
                if (cy - 1 >= 0) qTail = trySpread(cur - layer, nextLv, lightGrid, queue, qTail);
            }
        }

        int trySpread(int nIdx, int nextLv, byte[] lightGrid, int[] queue, int qTail) {
            if ((lightGrid[nIdx] & 0xFF) >= nextLv) return qTail;
            int v = kindGrid[nIdx] & 0xFF;
            if (v == 0) return qTail; // untouched solid wood blocks light
            if (!isLightTransparent(KINDS[v - 1])) return qTail;
            lightGrid[nIdx] = (byte) nextLv;
            queue[qTail++] = nIdx;
            if (qTail == queue.length) qTail = 0;
            return qTail;
        }

        // 11. Pack non-empty edits into per-chunk primitive long[] arrays in canonical (y, lx, lz) order
        Map<Long, long[]> packByChunk() {
            Map<Long, List<Long>> temp = new HashMap<>();
            for (int y = Math.max(oy, minY); y <= Math.min(oy + sy - 1, maxY); y++) {
                for (int z = Math.max(oz, minZ); z <= Math.min(oz + sz - 1, maxZ); z++) {
                    for (int x = Math.max(ox, minX); x <= Math.min(ox + sx - 1, maxX); x++) {
                        int i = idx(x, y, z);
                        int v = kindGrid[i] & 0xFF;
                        if (v == 0) continue;
                        long key = chunkKey(x >> 4, z >> 4);
                        long packed = packEdit(x & 15, z & 15, y, KINDS[v - 1], metaGrid[i] & 0xFF);
                        temp.computeIfAbsent(key, k -> new ArrayList<>()).add(packed);
                        totalPacked++;
                    }
                }
            }
            Map<Long, long[]> result = new HashMap<>(temp.size() * 2);
            for (var e : temp.entrySet()) {
                List<Long> list = e.getValue();
                long[] arr = new long[list.size()];
                for (int i = 0; i < arr.length; i++) arr[i] = list.get(i);
                result.put(e.getKey(), arr);
            }
            return result;
        }

        static double wrapAngle(double a) {
            while (a > Math.PI) a -= 2 * Math.PI;
            while (a < -Math.PI) a += 2 * Math.PI;
            return a;
        }

        static int cardinalToward(int x0, int z0, int x1, int z1) {
            int dx = x1 - x0, dz = z1 - z0;
            if (Math.abs(dx) >= Math.abs(dz)) return dx >= 0 ? DIR_E : DIR_W;
            return dz >= 0 ? DIR_S : DIR_N;
        }

        static <T> void shuffle(List<T> list, SplittableRandom rng) {
            for (int i = list.size() - 1; i > 0; i--) {
                int j = rng.nextInt(i + 1);
                T tmp = list.get(i);
                list.set(i, list.get(j));
                list.set(j, tmp);
            }
        }

        static final class UnionFind {
            final int[] parent;
            UnionFind(int n) {
                parent = new int[n];
                for (int i = 0; i < n; i++) parent[i] = i;
            }
            int find(int x) {
                while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x]; }
                return x;
            }
            boolean union(int a, int b) {
                int ra = find(a), rb = find(b);
                if (ra == rb) return false;
                parent[ra] = rb;
                return true;
            }
        }
    }
}
