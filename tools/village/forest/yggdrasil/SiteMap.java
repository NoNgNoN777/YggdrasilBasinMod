package forest.yggdrasil;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * Top-down map of one village basin, drawn from the mod's real VillageSite and terrain plan (fake biomes from Preview):
 * pad squircle, blend ring, jigsaw box, start chunk, the link and dock paths (painted by the terrain plan) and the pier.
 * usage: SiteMap seed CENTER[:port] out.png halfWidth
 */
public class SiteMap {
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        String want = a[1];
        File out = new File(a[2]);
        int half = Integer.parseInt(a[3]);
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        for (int gx = -8; gx <= 8; gx++) for (int gz = -8; gz <= 8; gz++) {
            BasinLayout L = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
            if (!L.center.name().equals(want.split(":")[0])) continue;
            VillageSite v = L.village();
            if (v == null) continue;
            draw(L, v, out, half, want.endsWith(":port"));
            System.out.println(gx + "," + gz + " " + L.typeName() + " start chunk " + v.chunkX + "," + v.chunkZ + " padY " + v.padY
                + " relief " + v.relief + " link " + (v.link != null) + " dock " + v.dock.toString());
            return;
        }
        System.out.println("none");
    }

    static void draw(BasinLayout L, VillageSite v, File out, int half, boolean port) throws Exception {
        // :port centres between the pad and the pier, otherwise between the pad and the tree.
        double cx = (v.x + (port ? v.dock.x() : L.treeX)) / 2, cz = (v.z + (port ? v.dock.z() : L.treeZ)) / 2;
        int n = 900;
        double k = 2.0 * half / n;
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        Terrain.Column c = new Terrain.Column();
        for (int px = 0; px < n; px++) for (int pz = 0; pz < n; pz++) {
            int x = (int) Math.floor(cx - half + px * k), z = (int) Math.floor(cz - half + pz * k);
            Terrain.plan(L, x, z, Preview.fakeTop(L.seed, x, z, false), 63, c);
            boolean sea = Preview.FAKE.water(x, z) == 2 && c.kind == Terrain.Kind.UNTOUCHED;
            Color col;
            if (c.deck != Terrain.NONE) col = new Color(120, 84, 50);
            else if (sea || c.water != Terrain.NONE && c.water >= c.y) col = new Color(60, 112, 205);
            else if (c.path) col = new Color(224, 194, 128);
            else if (c.kind == Terrain.Kind.FLOOR) col = new Color(92, 156, 64);
            else if (c.kind == Terrain.Kind.BAND) col = L.style == BasinLayout.CliffStyle.TERRACOTTA ? new Color(170, 96, 60) : new Color(138, 136, 130);
            else col = new Color(110, 132, 92);
            img.setRGB(px, pz, col.getRGB());
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        java.util.function.DoubleUnaryOperator X = w -> (w - (cx - half)) / k, Z = w -> (w - (cz - half)) / k;
        // Paths again, thicker, so they read at this scale.
        g.setColor(new Color(250, 220, 120));
        g.setStroke(new BasicStroke(4f));
        for (BasinLayout.Polyline p : new BasinLayout.Polyline[] {v.link, v.dockPath}) {
            if (p == null) continue;
            for (int i = 1; i < p.n; i++) g.draw(new Line2D.Double(X.applyAsDouble(p.x[i - 1]), Z.applyAsDouble(p.z[i - 1]), X.applyAsDouble(p.x[i]), Z.applyAsDouble(p.z[i])));
        }
        TreeShape t = L.tree();
        double tr = TreeShape.TRUNK_R / k, cr = (TreeShape.TRUNK_R + t.groundReach) / k;
        g.setColor(new Color(40, 90, 30, 120));
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - cr, Z.applyAsDouble(L.treeZ) - cr, 2 * cr, 2 * cr));
        g.setColor(new Color(60, 40, 24));
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - tr, Z.applyAsDouble(L.treeZ) - tr, 2 * tr, 2 * tr));
        Path2D pad = squircle(v.x, v.z, VillageSite.A, X, Z), blend = squircle(v.x, v.z, VillageSite.A + VillageSite.BLEND, X, Z);
        g.setColor(new Color(255, 236, 170, 90));
        g.fill(pad);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(3f));
        g.draw(pad);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {10f, 7f}, 0f));
        g.draw(blend);
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(new Color(255, 255, 255, 170));
        g.draw(new Rectangle2D.Double(X.applyAsDouble(v.x - VillageSite.REACH_ALONG), Z.applyAsDouble(v.z - VillageSite.REACH_ALONG),
            2 * VillageSite.REACH_ALONG / k, 2 * VillageSite.REACH_ALONG / k));
        g.setColor(new Color(240, 200, 60));
        g.fill(new Rectangle2D.Double(X.applyAsDouble(v.x), Z.applyAsDouble(v.z), 16 / k, 16 / k));
        if (v.dock != null) {
            g.setColor(new Color(220, 60, 50));
            g.fill(new Rectangle2D.Double(X.applyAsDouble(v.dock.x()) - 8, Z.applyAsDouble(v.dock.z()) - 8, 16, 16));
        }
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(4f));
        g.draw(new Line2D.Double(20, n - 24, 20 + 100 / k, n - 24));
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
