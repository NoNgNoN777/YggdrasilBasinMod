package forest.yggdrasil;
import java.util.*;
/** Prototype of the Rootbank village site search: a flat-enough dry disk on the basin floor, near a creek, away from the tree. */
public class SiteProbe {
    static final int R = 64, BLEND = 20;
    public static void main(String[] a) {
        long seed = Long.parseLong(a[0]); int span = Integer.parseInt(a[1]);
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        int basins = 0, eligible = 0, riverside = 0, walkNear = 0, seaRiver = 0; double relief = 0; List<String> ex = new ArrayList<>();
        Map<String,Integer> byCenter = new TreeMap<>(), byCenterOk = new TreeMap<>();
        for (int gx = -span; gx <= span; gx++) for (int gz = -span; gz <= span; gz++) {
            BasinLayout L = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
            basins++; byCenter.merge(L.center.name(), 1, Integer::sum);
            double[] best = site(L);
            if (best == null) continue;
            eligible++; byCenterOk.merge(L.center.name(), 1, Integer::sum);
            relief += best[3];
            if (best[4] < R + 40) riverside++;
            if (best[5] < R + 60) walkNear++;
            if (L.seaFall != null) seaRiver++;
            if (ex.size() < 6) ex.add(String.format(Locale.ROOT, "%d,%d %s site %.0f %.0f padY=%.0f relief=%.0f creek=%.0f walk=%.0f tree=%.0f", gx, gz, L.typeName(), best[0], best[1], best[2], best[3], best[4], best[5], best[6]));
        }
        ex.forEach(System.out::println);
        System.out.printf("seed %d: basins=%d eligible=%d (%.0f%%) riverside=%d walkwayNear=%d seaFallBasins=%d meanRelief=%.1f%n", seed, basins, eligible, 100.0*eligible/basins, riverside, walkNear, seaRiver, relief/Math.max(1,eligible));
        System.out.println("by centre: " + byCenter + "\n eligible: " + byCenterOk);
    }
    /** {x, z, padY, relief, creekEdgeFromCentre, walkFromCentre, treeDist} of the best site, or null. */
    static double[] site(BasinLayout L) {
        TreeShape t = L.tree();
        double minTree = TreeShape.TRUNK_R + t.groundReach + 60;
        double[] best = null; double bestScore = Double.POSITIVE_INFINITY;
        BasinLayout.Shape s = new BasinLayout.Shape();
        double cx0 = L.basin.x(), cz0 = L.basin.z(), ext = L.extent;
        for (double x = cx0 - ext; x <= cx0 + ext; x += 24) for (double z = cz0 - ext; z <= cz0 + ext; z += 24) {
            double dt = Math.hypot(x - L.treeX, z - L.treeZ);
            if (dt < Math.max(160, minTree)) continue;
            L.shape(x, z, s);
            if (s.u < L.band(x, z, s.hw) + R + BLEND) continue;   // whole disk on the floor, cheap first cut
            double lo = 1e9, hi = -1e9, sum = 0; int n = 0; boolean ok = true;
            for (double dx = -(R + BLEND); dx <= R + BLEND && ok; dx += 8) for (double dz = -(R + BLEND); dz <= R + BLEND && ok; dz += 8) {
                double rr = Math.hypot(dx, dz); if (rr > R + BLEND) continue;
                double px = x + dx, pz = z + dz;
                L.shape(px, pz, s);
                if (s.u < L.band(px, pz, s.hw) + 8) { ok = false; break; }
                if (L.waterEdge(px, pz, null) < 4 || L.waterfallDistance(px, pz) < 40 || L.onRamp(px, pz, 8)) { ok = false; break; }
                double f = L.floorY(px, pz);
                if (L.fan(px, pz, 90, f) > f + .5 || L.ringWall(px, pz, f) != Double.NEGATIVE_INFINITY) { ok = false; break; }
                if (rr <= R) { lo = Math.min(lo, f); hi = Math.max(hi, f); sum += f; n++; }
            }
            if (!ok || hi - lo > 8) continue;
            double creek = L.waterEdge(x, z, null), walk = L.walkDistance(x, z);
            double score = (hi - lo) * 3 + (creek <= R + 40 ? -100 : 0) + Math.min(walk, 200) * .2 + Math.abs(dt - 320) * .05;
            if (score < bestScore) { bestScore = score; best = new double[] {x, z, Math.round(sum / n), hi - lo, creek, walk, dt}; }
        }
        return best;
    }
}
