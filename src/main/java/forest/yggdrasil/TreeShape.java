package forest.yggdrasil;

import java.util.ArrayList;
import java.util.List;

/**
 * Skeleton of one basin's world tree in world coordinates: tapered limbs plus ellipsoid crowns. The height matches
 * 0.1.0; trunk, roots, branches and crowns are scaled up so the trunk is about 2.5 times as wide.
 */
final class TreeShape {
    static final double SCALE = 2.5;
    static final double TRUNK_R = 19 * SCALE;
    static final int TOP_Y = 316;

    enum Form { TIERED, SPREADING, TWIN }
    final Form form;

    enum Part { TRUNK, BRANCH, ROOT, GATE }

    record Limb(double ax, double ay, double az, double vx, double vy, double vz, double len2, double ra, double rb,
                Part part, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        double projection(double x, double y, double z) {
            return len2 == 0 ? 0 : Math.clamp((x*vx + y*vy + z*vz) / len2, 0, 1);
        }
        double radius(double t) { return ra + (rb-ra)*t; }
        boolean contains(int x, int y, int z) {
            if (x<minX || x>maxX || y<minY || y>maxY || z<minZ || z>maxZ) return false;
            double dx=x+.5-ax, dy=y+.5-ay, dz=z+.5-az;
            double t=projection(dx,dy,dz), r=radius(t);
            dx-=t*vx; dy-=t*vy; dz-=t*vz;
            return dx*dx+dy*dy+dz*dz<=r*r;
        }
    }

    record Crown(double x, double y, double z, double w, double h) {}

    /** A glowing sap streak: starts under a branch fork and winds down the trunk surface to the ground. */
    record Streak(double angle, double topY, double phase) {}

    static final int NO_GLOW = 0, SHROOM = 1, GLOWSTONE = 2;

    private record V(double x, double y, double z) {}

    record Root(double angle, double archX, double archZ, double footX, double footZ) {}
    final List<Root> roots = new ArrayList<>();
    private volatile RootLightPaths rootLights;
    RootLightPaths rootLights() {
        RootLightPaths result = rootLights;
        if (result == null) synchronized (this) {
            if ((result = rootLights) == null) rootLights = result = new RootLightPaths(this, layout.treeX, layout.treeZ);
        }
        return result;
    }

    final List<Limb> limbs = new ArrayList<>();
    final List<Crown> crowns = new ArrayList<>();
    final List<Streak> streaks = new ArrayList<>();
    final int baseY;
    final long seed;
    /** Horizontal reach of roots above ground; small trees keep out of this circle. */
    final double groundReach = TRUNK_R * 3.2 + 34;
    /** Horizontal reach of the crowns; the ground-light grid covers everything inside it. */
    double canopyReach;
    private final BasinLayout layout;
    int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;

    TreeShape(BasinLayout layout) {
        this.layout = layout;
        this.seed = layout.seed ^ 0x54524545L;
        this.baseY = layout.treeBaseY;
        long formSeed = Noise.hash(seed, layout.basin.gridX(), layout.basin.gridZ());
        form = Form.values()[Math.floorMod(formSeed, 3)];
        double spread = .90 + .20 * Noise.unit(Noise.mix(formSeed));
        double a0 = layout.treeAngle;
        V base = new V(layout.treeX, baseY, layout.treeZ);
        double height = TOP_Y - baseY;
        double step = (height - 14) / 12;

        limb(new V(base.x, base.y - 8, base.z), new V(base.x, base.y + 34, base.z), TRUNK_R * 1.12, TRUNK_R * .97, Part.TRUNK);
        V last = base;
        double radius = TRUNK_R;
        for (int level = 1; level <= 12; level++) {
            V next = new V(base.x + 7 * Math.sin(level * .63 + a0), base.y + level * step, base.z + 6 * Math.sin(level * .89 + a0));
            double width = Math.max(2.2, TRUNK_R * (1 - level / 12.6));
            limb(last, next, radius, width, Part.TRUNK);
            if (form == Form.TWIN && level == 6) {
                for (int side = 0; side < 2; side++) {
                    double angle = a0 + side * Math.PI;
                    double reach = (side == 0 ? 74 : 87) * spread;
                    V shoulder = offset(next, angle, reach * .65, height * .20);
                    V tip = offset(shoulder, angle + .18, reach * .35, TOP_Y - 12 - shoulder.y - 7 * side);
                    limb(next, shoulder, width * .88, width * .58, Part.BRANCH);
                    limb(shoulder, tip, width * .58, 3, Part.BRANCH);
                    crown(tip, 42, 11);
                    for (int sign : new int[]{-1, 1}) {
                        V twig = offset(shoulder, angle + sign * .98, 50 * spread, 26);
                        limb(shoulder, twig, width * .43, 2, Part.BRANCH);
                        crown(twig, 38, 10);
                    }
                    streaks.add(new Streak(angle, next.y, side));
                }
                break;
            }
            if (level >= 5 && level <= 10 && (form != Form.TIERED || level % 2 == 1)) {
                for (int k = 0; k < 3; k++) {
                    double angle = level * 2.39996 + k * 2.0944 + a0;
                    double length = 1.55 * (35 + 70 * Math.sin((level - 4) * Math.PI / 9));
                    length *= spread;
                    if (form == Form.SPREADING) length *= .93 + .36 * Math.cos(angle - a0);
                    V fork = offset(next, angle, length * .48, 22);
                    V tip = offset(fork, angle + .17, length * .52, 20);
                    limb(next, fork, width * .8, width * .42, Part.BRANCH);
                    limb(fork, tip, width * .42, 2.2, Part.BRANCH);
                    for (int sign : new int[] {-1, 1}) {
                        V twig = offset(fork, angle + sign * .7, length * .44, 30);
                        limb(fork, twig, width * .34, 1.6, Part.BRANCH);
                        crown(twig, 30, form == Form.TIERED ? 7 : 11);
                    }
                    crown(tip, 36, form == Form.TIERED ? 8 : 13);
                    crown(fork, 20, 9);
                    streaks.add(new Streak(angle, next.y, level * 1.7 + k));
                }
            }
            last = next;
            radius = width;
        }
        if (form != Form.TWIN) {
            limb(last, new V(base.x, TOP_Y, base.z), 2.2, 1.2, Part.TRUNK);
            crown(new V(base.x, TOP_Y - 7, base.z), 26, 9);
        }
        for (Crown c : crowns) canopyReach = Math.max(canopyReach, Math.hypot(c.x - base.x, c.z - base.z) + c.w);


        // Ordinary roots, skipping any that would cross a walkway close to the ground.
        for (int i = 0; i < 12; i++) {
            double a = i * 2.39996 + a0;
            boolean blocks = false;
            for (double g : layout.approaches) {
                double d = wrap(g - a);
                if (d > -.12 && d < .48) blocks = true;
            }
            if (blocks) continue;
            V shoulder = offset(base, a, TRUNK_R * .82, TRUNK_R * .72);
            V arch = offset(base, a + .12, TRUNK_R * 1.95 + (i % 3) * 6, 24 + (i % 4) * 3);
            V foot = offset(base, a + .25, TRUNK_R * 3.2 + (i % 3) * 12, -3);
            V deep = offset(foot, a + .55, 60, -40);
            limb(shoulder, base, 20, TRUNK_R * .92, Part.ROOT);
            limb(shoulder, arch, 20, 11, Part.ROOT);
            limb(arch, foot, 11, 7, Part.ROOT);
            limb(foot, deep, 7, 2.5, Part.ROOT);
            roots.add(new Root(Math.atan2(shoulder.z - base.z, shoulder.x - base.x), arch.x, arch.z, foot.x, foot.z));
        }
        // Gate roots arch right over each walkway so the path runs underneath.
        for (double g : layout.approaches) {
            V shoulder = offset(base, g - .45, TRUNK_R * .85, TRUNK_R * .7);
            V arch = offset(base, g + .02, TRUNK_R * 2.0, 31);
            V foot = offset(base, g + .42, TRUNK_R * 3.3, -3);
            V deep = offset(foot, g + .8, 55, -38);
            limb(shoulder, base, 18, TRUNK_R * .9, Part.GATE);
            limb(shoulder, arch, 18, 10, Part.GATE);
            limb(arch, foot, 10, 7, Part.GATE);
            limb(foot, deep, 7, 2.5, Part.GATE);
            roots.add(new Root(Math.atan2(shoulder.z - base.z, shoulder.x - base.x), arch.x, arch.z, foot.x, foot.z));
        }
    }

    /** Shroomlight on the outer shell, mostly low on roots and trunk and on undersides that face the ground. */
    boolean glow(Limb limb, int x, int y, int z, double normalY) {
        double h = y - baseY, q;
        switch (limb.part) {
            case GATE -> q = h < 50 ? (normalY < -.2 ? .1 : .025) : 0;
            case ROOT -> q = h < 45 && h > -2 ? (normalY < -.25 ? .022 : .007) : 0;
            case TRUNK -> q = h < 70 && h > -2 ? (h < 28 ? .013 : .006) : 0;
            default -> q = 0;
        }
        if (q == 0) return false;
        if (limb.part != Part.TRUNK && Math.hypot(x + .5 - layout.treeX, z + .5 - layout.treeZ) < TRUNK_R * 1.1) return false;
        if (layout.walkDistance(x + .5, z + .5) < 14) q *= 3;
        return Noise.unit(Noise.hash(seed, Math.floorDiv(x, 3), Math.floorDiv(y, 3), Math.floorDiv(z, 3))) < q;
    }

    /**
     * Light for a shell block: a sap streak on the trunk (Shroomlight with a Glowstone bead every few blocks), or the
     * scattered Shroomlight above. ox/oz is the block's offset from the limb axis.
     */
    int light(Limb limb, int x, int y, int z, double normalY, double ox, double oz) {
        if (limb.part == Part.TRUNK) {
            int streak = trunkStreak(y, ox, oz);
            if (streak != NO_GLOW) return streak;
        }
        return glow(limb, x, y, z, normalY) ? SHROOM : NO_GLOW;
    }

    int trunkStreak(int y, double ox, double oz) {
        if (y > baseY - 2) {
            double r = Math.hypot(ox, oz);
            if (r > 2.5) {
                double a = Math.atan2(oz, ox);
                for (Streak s : streaks) {
                    if (y > s.topY) continue;
                    double want = s.angle + .22 * Math.sin(y * .09 + s.phase) + .08 * Math.sin(y * .31 + s.phase * 2);
                    double d = Math.abs(Math.atan2(Math.sin(a - want), Math.cos(a - want))) * r;
                    if (d < .75) return Math.floorMod(y, 6) == 0 ? GLOWSTONE : SHROOM;
                }
            }
        }
        return NO_GLOW;
    }

    /** Ground-light grid under the roots and crown: one flush Shroomlight every 12 blocks keeps block light above 0. */
    boolean groundLight(int x, int z) {
        if (Math.floorMod(x, 12) != 6 || Math.floorMod(z, 12) != 6) return false;
        double d = Math.hypot(x + .5 - layout.treeX, z + .5 - layout.treeZ);
        // Cover the crown and the roots: a narrow two-stem crown can be smaller than the root spread.
        return d > TRUNK_R + 2 && d < Math.max(canopyReach, groundReach + 10);
    }

    private void limb(V a, V b, double ra, double rb, Part part) {
        double r = Math.max(ra, rb);
        int x0 = (int) Math.floor(Math.min(a.x, b.x) - r), x1 = (int) Math.ceil(Math.max(a.x, b.x) + r);
        int z0 = (int) Math.floor(Math.min(a.z, b.z) - r), z1 = (int) Math.ceil(Math.max(a.z, b.z) + r);
        int y0 = (int) Math.floor(Math.min(a.y, b.y) - r), y1 = (int) Math.ceil(Math.max(a.y, b.y) + r);
        double vx = b.x - a.x, vy = b.y - a.y, vz = b.z - a.z;
        limbs.add(new Limb(a.x, a.y, a.z, vx, vy, vz, vx * vx + vy * vy + vz * vz, ra, rb, part, x0, y0, z0, x1, y1, z1));
        grow(x0, z0, x1, z1);
    }

    private void crown(V c, double w, double h) {
        crowns.add(new Crown(c.x, c.y, c.z, w, h));
        grow((int) Math.floor(c.x - w), (int) Math.floor(c.z - w), (int) Math.ceil(c.x + w), (int) Math.ceil(c.z + w));
    }

    private void grow(int x0, int z0, int x1, int z1) {
        minX = Math.min(minX, x0); minZ = Math.min(minZ, z0);
        maxX = Math.max(maxX, x1); maxZ = Math.max(maxZ, z1);
    }

    private static V offset(V p, double a, double d, double dy) {
        return new V(p.x + Math.cos(a) * d, p.y + dy, p.z + Math.sin(a) * d);
    }

    private static double wrap(double a) {
        a %= Math.PI * 2;
        if (a > Math.PI) a -= Math.PI * 2;
        if (a < -Math.PI) a += Math.PI * 2;
        return a;
    }
}
