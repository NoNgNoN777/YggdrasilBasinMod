package forest.yggdrasil;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Top-down plan of one basin with the prototype village site: squircle pad, blend ring, jigsaw box, start chunk,
 * link path to the nearest walkway and the dock on the nearest wide water within DOCK_REACH of the pad.
 * usage: SiteMap seed CENTER[:river|:dock] out.png halfWidth   (ignores the 25% roll so any basin can be drawn)
 */
public class SiteMap {
    static final int DOCK_REACH = 80;

    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        String want = a[1];
        File out = new File(a[2]);
        int half = Integer.parseInt(a[3]);
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        for (int gx = -5; gx <= 5; gx++) for (int gz = -5; gz <= 5; gz++) {
            BasinLayout L = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
            if (!L.center.name().equals(want.split(":")[0])) continue;
            SiteProbe.Result r = SiteProbe.site(L);
            if (r == null) continue;
            double[] dock = dock(L, r);
            if (want.endsWith(":dock") && dock == null) continue;
            draw(L, r, dock, out, half);
            System.out.printf("%d,%d %s start chunk %d,%d padY %d relief %d dock %s%n", gx, gz, L.typeName(), r.chunkX, r.chunkZ, r.padY, r.relief,
                dock == null ? "none" : String.format("%.0f %.0f (%.0f from the pad)", dock[0], dock[1], dock[2]));
            return;
        }
        System.out.println("none");
    }

    /** {x, z, distance from the pad's outer edge} of the nearest wide water (6+ across) within DOCK_REACH, or null. */
    static double[] dock(BasinLayout L, SiteProbe.Result r) {
        double[] best = null;
        for (int ang = 0; ang < 360; ang += 3) {
            double ux = Math.cos(Math.toRadians(ang)), uz = Math.sin(Math.toRadians(ang)), edge = 0;
            for (double t = 0; t < 200; t += 1) if (SiteProbe.pad(ux * t, uz * t) > SiteProbe.A + SiteProbe.BLEND) { edge = t; break; }
            for (double t = edge; t < edge + DOCK_REACH; t += 2) {
                double x = r.x + ux * t, z = r.z + uz * t;
                if (L.waterEdge(x, z, null) >= 0) continue;
                if (L.waterEdge(x + ux * 6, z + uz * 6, null) < -3 && (best == null || t - edge < best[2])) best = new double[] {x, z, t - edge};
                break;
            }
        }
        return best;
    }

    static void draw(BasinLayout L, SiteProbe.Result r, double[] dock, File out, int half) throws Exception {
        double cx = (r.x + L.treeX) / 2, cz = (r.z + L.treeZ) / 2;
        int N = 900;
        double k = 2.0 * half / N;
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
        Terrain.Column c = new Terrain.Column();
        for (int px = 0; px < N; px++) for (int pz = 0; pz < N; pz++) {
            int x = (int) Math.floor(cx - half + px * k), z = (int) Math.floor(cz - half + pz * k);
            Terrain.plan(L, x, z, Preview.fakeTop(L.seed, x, z, false), 63, c);
            boolean sea = Preview.FAKE.water(x, z) == 2 && c.kind == Terrain.Kind.UNTOUCHED;
            Color col;
            if (sea || c.water != Terrain.NONE && c.water >= c.y) col = new Color(60, 112, 205);
            else if (c.path) col = new Color(196, 168, 112);
            else if (c.kind == Terrain.Kind.FLOOR) col = new Color(92, 156, 64);
            else if (c.kind == Terrain.Kind.BAND) col = L.style == BasinLayout.CliffStyle.TERRACOTTA ? new Color(170, 96, 60) : new Color(138, 136, 130);
            else col = new Color(110, 132, 92);
            img.setRGB(px, pz, col.getRGB());
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        java.util.function.DoubleUnaryOperator X = v -> (v - (cx - half)) / k, Z = v -> (v - (cz - half)) / k;
        TreeShape t = L.tree();
        double tr = TreeShape.TRUNK_R / k, cr = (TreeShape.TRUNK_R + t.groundReach) / k;
        g.setColor(new Color(40, 90, 30, 120));
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - cr, Z.applyAsDouble(L.treeZ) - cr, 2 * cr, 2 * cr));
        g.setColor(new Color(60, 40, 24));
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - tr, Z.applyAsDouble(L.treeZ) - tr, 2 * tr, 2 * tr));
        // Pad (flat squircle), blend ring (dashed) and the jigsaw box (thin square)
        Path2D padShape = squircle(r.x, r.z, SiteProbe.A, X, Z), blend = squircle(r.x, r.z, SiteProbe.A + SiteProbe.BLEND, X, Z);
        g.setColor(new Color(255, 236, 170, 110));
        g.fill(padShape);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(3f));
        g.draw(padShape);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {10f, 7f}, 0f));
        g.draw(blend);
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(new Color(255, 255, 255, 170));
        double bx0 = X.applyAsDouble(r.x - SiteProbe.MAX_DIST), bz0 = Z.applyAsDouble(r.z - SiteProbe.MAX_DIST);
        g.draw(new Rectangle2D.Double(bx0, bz0, 2 * SiteProbe.MAX_DIST / k, 2 * SiteProbe.MAX_DIST / k));
        // Start chunk and bell
        g.setColor(new Color(240, 200, 60));
        g.fill(new Rectangle2D.Double(X.applyAsDouble(r.chunkX * 16), Z.applyAsDouble(r.chunkZ * 16), 16 / k, 16 / k));
        // Link to the nearest walkway point, when no walkway crosses the pad
        double wx = 0, wz = 0, wd = 1e18;
        for (BasinLayout.Polyline w : L.walkways) for (int i = 0; i < w.n; i++) {
            if (L.waterEdge(w.x[i], w.z[i], null) < 1) continue;   // boardwalks over the lake do not count
            double d = Math.hypot(w.x[i] - r.x, w.z[i] - r.z);
            if (d < wd) { wd = d; wx = w.x[i]; wz = w.z[i]; }
        }
        g.setColor(new Color(250, 220, 120));
        g.setStroke(new BasicStroke(5f));
        if (wd < 1e17 && SiteProbe.pad(wx - r.x, wz - r.z) > SiteProbe.A)
            g.draw(new Line2D.Double(X.applyAsDouble(r.x), Z.applyAsDouble(r.z), X.applyAsDouble(wx), Z.applyAsDouble(wz)));
        if (dock != null) {
            g.draw(new Line2D.Double(X.applyAsDouble(r.x), Z.applyAsDouble(r.z), X.applyAsDouble(dock[0]), Z.applyAsDouble(dock[1])));
            g.setColor(new Color(220, 60, 50));
            g.fill(new Rectangle2D.Double(X.applyAsDouble(dock[0]) - 9, Z.applyAsDouble(dock[1]) - 9, 18, 18));
        }
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(4f));
        g.draw(new Line2D.Double(20, N - 24, 20 + 100 / k, N - 24));
        g.dispose();
        ImageIO.write(img, "png", out);
    }

    static Path2D squircle(double x, double z, double a, java.util.function.DoubleUnaryOperator X, java.util.function.DoubleUnaryOperator Z) {
        Path2D p = new Path2D.Double();
        for (int i = 0; i <= 360; i++) {
            double t = Math.toRadians(i), ct = Math.cos(t), st = Math.sin(t);
            double px = x + a * Math.signum(ct) * Math.pow(Math.abs(ct), 1 / 3.0), pz = z + a * Math.signum(st) * Math.pow(Math.abs(st), 1 / 3.0);
            if (i == 0) p.moveTo(X.applyAsDouble(px), Z.applyAsDouble(pz));
            else p.lineTo(X.applyAsDouble(px), Z.applyAsDouble(pz));
        }
        p.closePath();
        return p;
    }
}
