package forest.yggdrasil;

import java.io.*;
import java.util.*;

/**
 * Dumps a coarse scene (ground plan + giant tree voxels) for the iso renderer.
 * args: seed pick outFile k radius [centerOnTree=1]
 * pick: type:LOBED | center:LAKE | form:TWIN | style:STONE ...  (first matching basin, land preferred)
 * line: i j groundY water kind flag treeRuns   (treeRuns "-" or y0:y1:t,... in blocks, t = L leaf, W wood)
 */
public class Scene {
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        String[] pick = a[1].split(":");
        int k = Integer.parseInt(a[3]), radius = Integer.parseInt(a[4]);
        BasinLayout L = null;
        for (int pass = 0; pass < 2 && L == null; pass++)
            outer:
            for (int gx = -8; gx <= 8; gx++) for (int gz = -8; gz <= 8; gz++) {
                BasinLayout l = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
                if (pass == 0 && l.seaFall != null) continue;
                String v = switch (pick[0]) {
                    case "type" -> l.type.name();
                    case "center" -> l.center.name();
                    case "form" -> l.tree().form.name();
                    case "style" -> l.style.name();
                    default -> "";
                };
                if (v.equals(pick[1]) && (pick.length < 3 || l.type.name().equals(pick[2]))) { L = l; break outer; }
            }
        if (L == null) throw new RuntimeException("no basin for " + a[1]);
        TreeShape t = L.tree();
        double cx = a.length > 5 && a[5].equals("0") ? L.basin.x() : L.treeX, cz = a.length > 5 && a[5].equals("0") ? L.basin.z() : L.treeZ;
        int n = 2 * radius / k, x0 = (int) cx - radius, z0 = (int) cz - radius;
        Terrain.Column c = new Terrain.Column();
        try (PrintWriter w = new PrintWriter(new File(a[2]), "UTF-8")) {
            w.printf(Locale.ROOT, "# %s | form %s | k %d | n %d | style %s | tree %.0f %.0f | base %d%n", L.typeName(), t.form, k, n, L.style, L.treeX, L.treeZ, L.treeBaseY);
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                int x = x0 + i * k + k / 2, z = z0 + j * k + k / 2;
                int top = Preview.fakeTop(L.seed, x, z, false);
                Terrain.plan(L, x, z, top, 63, c);
                boolean sea = Preview.FAKE.water(x, z) == 2 && c.kind == Terrain.Kind.UNTOUCHED;
                int flag = sea ? 1 : c.path ? 2 : Terrain.waterfall(L, x, z) == 2 ? 3 : 0;
                StringBuilder runs = new StringBuilder();
                if (x + k >= t.minX && x - k <= t.maxX && z + k >= t.minZ && z - k <= t.maxZ) {
                    char prev = 0;
                    int start = 0;
                    for (int y = -40; y <= 330; y += k) {
                        char m = voxel(t, x + .5, y + k / 2.0, z + .5, k);
                        if (m != prev) {
                            if (prev != 0) runs.append(start).append(':').append(y - 1).append(':').append(prev).append(',');
                            prev = m;
                            start = y;
                        }
                    }
                    if (prev != 0) runs.append(start).append(':').append(330).append(':').append(prev).append(',');
                }
                w.printf(Locale.ROOT, "%d %d %d %d %s %d %s%n", i, j, c.y, c.water == Terrain.NONE ? -999 : c.water, c.kind, flag,
                    runs.length() == 0 ? "-" : runs.substring(0, runs.length() - 1));
            }
        }
        System.out.println("ok " + L.typeName() + " form " + t.form + " -> " + a[2]);
    }

    /** What fills the voxel around (x,y,z): W wood, L leaves, 0 nothing. Cell half-size k/2 is added as slack. */
    static char voxel(TreeShape t, double x, double y, double z, int k) {
        double slack = k * .5;
        for (TreeShape.Limb l : t.limbs) {
            if (x < l.minX() - slack || x > l.maxX() + slack || z < l.minZ() - slack || z > l.maxZ() + slack || y < l.minY() - slack || y > l.maxY() + slack) continue;
            double px = x - l.ax(), py = y - l.ay(), pz = z - l.az();
            double s = Math.max(0, Math.min(1, (px * l.vx() + py * l.vy() + pz * l.vz()) / l.len2()));
            double dx = px - l.vx() * s, dy = py - l.vy() * s, dz = pz - l.vz() * s;
            double r = l.ra() + (l.rb() - l.ra()) * s + slack * .7;
            if (dx * dx + dy * dy + dz * dz <= r * r) return 'W';
        }
        for (TreeShape.Crown c : t.crowns) {
            double norm = ((x - c.x()) * (x - c.x()) + (z - c.z()) * (z - c.z())) / ((c.w() + slack) * (c.w() + slack));
            if (norm > 1) continue;
            double h = c.h() * Math.sqrt(1 - norm) + slack * .5;
            if (Math.abs(y - c.y()) <= h) return 'L';
        }
        return 0;
    }
}
