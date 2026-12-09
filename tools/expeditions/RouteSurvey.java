package forest.yggdrasil;

import java.io.PrintWriter;
import java.util.Locale;

/** Geometry survey only. Distances are horizontal and do not certify a playable route. */
public class RouteSurvey {
    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        long[] seeds = {12345, 42, 9876, 2715643205197661502L};
        try (PrintWriter sample = new PrintWriter(args[0], "UTF-8");
             PrintWriter rows = args.length > 1 ? new PrintWriter(args[1], "UTF-8")
                 : new PrintWriter(java.io.Writer.nullWriter())) {
            rows.print("seed,cell_x,cell_z,basin_x,basin_z,tree_x,tree_y,tree_z,town_x,pad_y,town_z,dock_x,deck_y,dock_z,dock_ax,dock_az,dock_length,creek_near_arch\n");
            boolean saved = false;
            for (long seed : seeds) {
                BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
                int towns = 0, close = 0;
                double maxOffset = 0;
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                    Basin basin = Basin.cell(seed, x, z);
                    BasinLayout l = basin.layout(seed);
                    maxOffset = Math.max(maxOffset, Math.hypot(l.treeX-basin.x(), l.treeZ-basin.z()));
                    VillageSite v = l.village();
                    rows.printf("%d,%d,%d,%d,%d,%.1f,%d,%.1f,", seed,x,z,basin.x(),basin.z(),l.treeX,l.treeBaseY,l.treeZ);
                    if (v == null) {
                        rows.print(",,,,,,,,,na\n");
                        continue;
                    }
                    towns++;
                    // The exact widened segment is a slice of the original creek.
                    var creek = l.creeks.stream().min(java.util.Comparator.comparingDouble(c ->
                        c.distance(v.harbour.x[v.harbour.n/2], v.harbour.z[v.harbour.n/2], null))).orElseThrow();
                    double gap = Double.POSITIVE_INFINITY;
                    for (var r : l.tree().roots)
                        gap = Math.min(gap, creek.distance(r.archX(), r.archZ(), null));
                    var dock = v.dock;
                    rows.printf("%.0f,%d,%.0f,%d,%d,%d,%d,%d,%d,%b\n", v.x,v.padY,v.z,dock.x(),
                        l.waterY+1,dock.z(),dock.ax(),dock.az(),dock.length(),gap<=16);
                    if (gap > 16) continue;
                    close++;
                    if (saved) continue;
                    saved = true;
                    sample.printf("cell %d %d %d %d %d%n",seed,x,z,basin.x(),basin.z());
                    sample.printf("tree %.1f %.1f%n",l.treeX,l.treeZ);
                    sample.printf("town %.1f %.1f%n",v.x,v.z);
                    sample.printf("dock %d %d%n",v.dock.x(),v.dock.z());
                    for (var c : l.creeks) for (int i=0; i<c.n; i++)
                        sample.printf("creek %d %.1f %.1f%n",l.creeks.indexOf(c),c.x[i],c.z[i]);
                    for (var r : l.tree().roots) sample.printf("arch %.1f %.1f%n",r.archX(),r.archZ());
                    for (var b : l.tree().limbs) if (b.part()==TreeShape.Part.BRANCH)
                        sample.printf("branch %.1f %.1f %.1f %.1f %.1f %.1f%n",b.ax(),b.ay(),b.az(),b.vx(),b.vy(),b.vz());
                }
                System.out.printf("%d 25 %d %d %.1f%n",seed,towns,close,maxOffset);
            }
            if (rows.checkError() || sample.checkError()) throw new java.io.IOException("Could not write survey");
            if (!saved) throw new IllegalStateException("no example within survey bound");
        }
    }
}
