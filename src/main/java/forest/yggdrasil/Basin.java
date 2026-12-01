package forest.yggdrasil;

import java.util.Random;

/**
 * One of four legacy sites survives in each 12,288-block region. The centre stays at least 1,600 blocks from the cell edge, more than the
 * 1,500 blocks any edit may reach, so a chunk only ever needs the basin of its own cell.
 */
public record Basin(int x, int z, double phase, int gridX, int gridZ) {
    private static final int SITE = 6144;
    public static final int CELL = SITE * 2;
    static final int MARGIN = 1600;

    public static Basin at(long seed, int x, int z) {
        return cell(seed, Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
    }

    static Basin cell(long seed, int regionX, int regionZ) {
        int pick = (int) Noise.hash(seed ^ 0x52415245L, regionX, regionZ) & 3;
        int gridX = 2 * regionX + (pick & 1), gridZ = 2 * regionZ + (pick >> 1);
        var random = new Random(seed ^ (gridX * 341873128712L) ^ (gridZ * 132897987541L));
        return new Basin(gridX * SITE + MARGIN + random.nextInt(SITE - 2 * MARGIN),
            gridZ * SITE + MARGIN + random.nextInt(SITE - 2 * MARGIN), random.nextDouble() * 6.2831853, gridX, gridZ);
    }

    public static Basin nearest(long seed, int x, int z) {
        Basin best = at(seed, x, z);
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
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
