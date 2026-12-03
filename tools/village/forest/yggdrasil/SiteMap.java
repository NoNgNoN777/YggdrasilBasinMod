package forest.yggdrasil;
import java.awt.*; import java.awt.geom.*; import java.awt.image.BufferedImage; import javax.imageio.ImageIO; import java.io.File; import java.util.*;
/** Top-down plan of one basin with the prototype village site: pad, blend ring, link path to the walkway, dock spot. */
public class SiteMap {
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]); String want = a[1]; File out = new File(a[2]); int half = Integer.parseInt(a[3]);
        Preview.FAKE = Preview.fakeBiomes(seed); BasinLayout.useBiomes(seed, Preview.FAKE);
        for (int gx = -4; gx <= 4; gx++) for (int gz = -4; gz <= 4; gz++) {
            BasinLayout L = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
            if (!L.center.name().equals(want.split(":")[0])) continue;
            boolean needRiver = want.endsWith(":river"), needDry = want.endsWith(":dry");
            double[] s = SiteProbe.site(L); if (s == null) continue;
            boolean river = s[4] <= SiteProbe.R + 40;
            if (needRiver && !river || needDry && river) continue;
            draw(L, s, out, half); System.out.printf("%d,%d %s site %.0f %.0f padY %.0f relief %.0f creek %.0f walk %.0f tree %.0f%n", gx, gz, L.typeName(), s[0], s[1], s[2], s[3], s[4], s[5], s[6]); return;
        }
        System.out.println("none");
    }
    static void draw(BasinLayout L, double[] s, File out, int half) throws Exception {
        double cx = (s[0] + L.treeX) / 2, cz = (s[1] + L.treeZ) / 2; int N = 900; double k = 2.0 * half / N;
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
        Terrain.Column c = new Terrain.Column();
        for (int px = 0; px < N; px++) for (int pz = 0; pz < N; pz++) {
            int x = (int) Math.floor(cx - half + px * k), z = (int) Math.floor(cz - half + pz * k);
            Terrain.plan(L, x, z, Preview.fakeTop(L.seed, x, z, false), 63, c);
            Color col;
            boolean sea = Preview.FAKE.water(x, z) == 2 && c.kind == Terrain.Kind.UNTOUCHED;
            if (sea || c.water != Terrain.NONE && c.water >= c.y) col = new Color(60, 112, 205);
            else if (c.path) col = new Color(196, 168, 112);
            else if (c.kind == Terrain.Kind.FLOOR) { int g = Math.max(0, Math.min(40, (c.y - 0) * 2)); col = new Color(84 + g / 2, 150 + g / 3, 64); }
            else if (c.kind == Terrain.Kind.BAND) col = L.style == BasinLayout.CliffStyle.TERRACOTTA ? new Color(170, 96, 60) : new Color(138, 136, 130);
            else col = new Color(110, 132, 92);
            img.setRGB(px, pz, col.getRGB());
        }
        Graphics2D g = img.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        java.util.function.DoubleUnaryOperator X = v -> (v - (cx - half)) / k, Z = v -> (v - (cz - half)) / k;
        double R = SiteProbe.R, B = SiteProbe.BLEND;
        // tree
        TreeShape t = L.tree(); double tr = TreeShape.TRUNK_R / k;
        g.setColor(new Color(60, 40, 24)); g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - tr, Z.applyAsDouble(L.treeZ) - tr, 2 * tr, 2 * tr));
        double cr = t.groundReach / k; g.setColor(new Color(40, 90, 30, 120)); g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - cr, Z.applyAsDouble(L.treeZ) - cr, 2 * cr, 2 * cr));
        // pad + blend ring
        double sx = X.applyAsDouble(s[0]), sz = Z.applyAsDouble(s[1]);
        g.setColor(new Color(255, 236, 170, 110)); g.fill(new Ellipse2D.Double(sx - R / k, sz - R / k, 2 * R / k, 2 * R / k));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {10f, 7f}, 0f));
        g.setColor(Color.WHITE); g.draw(new Ellipse2D.Double(sx - (R + B) / k, sz - (R + B) / k, 2 * (R + B) / k, 2 * (R + B) / k));
        g.setStroke(new BasicStroke(3f)); g.draw(new Ellipse2D.Double(sx - R / k, sz - R / k, 2 * R / k, 2 * R / k));
        // bell at the centre
        g.setColor(new Color(240, 200, 60)); g.fill(new Ellipse2D.Double(sx - 7, sz - 7, 14, 14));
        // link to the nearest walkway point
        double bx = 0, bz = 0, bd = 1e18;
        for (BasinLayout.Polyline w : L.walkways) for (int i = 0; i < w.n; i++) { double dd = Math.hypot(w.x[i] - s[0], w.z[i] - s[1]); if (dd < bd) { bd = dd; bx = w.x[i]; bz = w.z[i]; } }
        if (bd < 1e17 && bd > R) { g.setColor(new Color(250, 220, 120)); g.setStroke(new BasicStroke(5f)); double ux = (bx - s[0]) / bd, uz = (bz - s[1]) / bd;
            g.draw(new Line2D.Double(X.applyAsDouble(s[0] + ux * R * .6), Z.applyAsDouble(s[1] + uz * R * .6), X.applyAsDouble(bx), Z.applyAsDouble(bz))); }
        // dock at the nearest water edge when riverside
        if (s[4] <= R + 40) { double best = 1e9, dx = 0, dz = 0;
            for (int a = 0; a < 360; a += 3) { double r0 = R + 2; for (double rr = r0; rr < R + 46; rr += 2) { double x = s[0] + Math.cos(Math.toRadians(a)) * rr, z = s[1] + Math.sin(Math.toRadians(a)) * rr;
                if (L.waterEdge(x, z, null) < 0) { double xx = x + Math.cos(Math.toRadians(a)) * 6, zz = z + Math.sin(Math.toRadians(a)) * 6; if (L.waterEdge(xx, zz, null) < -3 && rr < best) { best = rr; dx = x; dz = z; } break; } } }
            if (best < 1e9) { g.setColor(new Color(220, 60, 50)); g.fill(new Rectangle2D.Double(X.applyAsDouble(dx) - 9, Z.applyAsDouble(dz) - 9, 18, 18)); } }
        // scale bar
        g.setColor(Color.WHITE); g.setStroke(new BasicStroke(4f)); g.draw(new Line2D.Double(20, N - 24, 20 + 100 / k, N - 24));
        g.dispose(); ImageIO.write(img, "png", out);
    }
}
