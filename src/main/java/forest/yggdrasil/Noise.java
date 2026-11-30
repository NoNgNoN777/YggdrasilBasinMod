package forest.yggdrasil;

/** Seeded hashing and 2D gradient noise. Pure Java so the basin layout can be previewed outside the game. */
final class Noise {
    private static final double[] GX = new double[256], GZ = new double[256];
    static {
        for (int i = 0; i < 256; i++) {
            double a = i * (Math.PI * 2 / 256);
            GX[i] = Math.cos(a);
            GZ[i] = Math.sin(a);
        }
    }

    private Noise() {}

    static long mix(long h) {
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33; h *= 0xc4ceb9fe1a85ec53L;
        return h ^ (h >>> 33);
    }

    static long hash(long seed, int x, int z) {
        return mix(seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL));
    }

    static long hash(long seed, int x, int y, int z) {
        return mix(hash(seed, x, z) ^ (y * 0x165667B19E3779F9L));
    }

    /** Uniform value in [0,1). */
    static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Gradient noise, roughly in [-1,1], one feature per unit. */
    static double gradient(long seed, double x, double z) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        double u = fx * fx * fx * (fx * (fx * 6 - 15) + 10), v = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        double a = dot(seed, x0, z0, fx, fz), b = dot(seed, x0 + 1, z0, fx - 1, fz);
        double c = dot(seed, x0, z0 + 1, fx, fz - 1), d = dot(seed, x0 + 1, z0 + 1, fx - 1, fz - 1);
        double r = (a + (b - a) * u) + ((c + (d - c) * u) - (a + (b - a) * u)) * v;
        return Math.max(-1, Math.min(1, r * 1.45));
    }

    private static double dot(long seed, int x, int z, double dx, double dz) {
        int i = (int) (hash(seed, x, z) & 255);
        return GX[i] * dx + GZ[i] * dz;
    }

    /** Fractal noise with the given wavelength in blocks. */
    static double fbm(long seed, double x, double z, double wavelength, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1 / wavelength;
        for (int i = 0; i < octaves; i++) {
            sum += amp * gradient(seed + i * 0x5DEECE66DL, x * f, z * f);
            norm += amp;
            amp *= .5;
            f *= 2.03;
        }
        return sum / norm;
    }

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }
}
