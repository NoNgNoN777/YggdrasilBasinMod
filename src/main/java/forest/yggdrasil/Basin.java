package forest.yggdrasil;

import java.util.Random;

/** One basin per grid cell. The centre is kept far enough from the cell edge that the whole layout stays inside it. */
public record Basin(int x, int z, double phase, int gridX, int gridZ) {
    static final int CELL = 3072;

    public static Basin at(long seed, int x, int z) {
        return cell(seed, Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
    }

    static Basin cell(long seed, int gridX, int gridZ) {
        var random = new Random(seed ^ (gridX * 341873128712L) ^ (gridZ * 132897987541L));
        return new Basin(gridX * CELL + 800 + random.nextInt(CELL - 1600),
            gridZ * CELL + 800 + random.nextInt(CELL - 1600), random.nextDouble() * 6.2831853, gridX, gridZ);
    }

    public static Basin nearest(long seed, int x, int z) {
        Basin best = at(seed, x, z);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            Basin other = cell(seed, Math.floorDiv(x, CELL) + i, Math.floorDiv(z, CELL) + j);
            if (Math.hypot(x - other.x, z - other.z) < Math.hypot(x - best.x, z - best.z)) best = other;
        }
        return best;
    }

    /** Cheap test before building the layout: can any edit of this basin reach (x,z)? */
    boolean reaches(double x, double z, double margin) {
        return Math.hypot(x - this.x, z - this.z) <= BasinLayout.MAX_EXTENT + margin;
    }

    public BasinLayout layout(long seed) {
        return BasinLayout.of(seed, this);
    }
}
