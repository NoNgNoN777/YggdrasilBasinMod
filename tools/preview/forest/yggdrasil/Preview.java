package forest.yggdrasil;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/** Offline top-down render and sanity checks of basin layouts. Not part of the mod. */
public final class Preview {
    static final int R = 760, N = 2 * R;

    public static void main(String[] args) throws Exception {
        long seed = Long.parseLong(args[0]);
        File out = new File(args[1]);
        out.mkdirs();
        boolean ocean = args.length > 3 && args[3].equals("ocean");
        if (args[2].equals("sheet")) {
            // One basin of each archetype, land and sea, on a 4x2 contact sheet.
            BufferedImage sheet = new BufferedImage(4 * 600, 2 * 600, BufferedImage.TYPE_INT_RGB);
            Map<BasinLayout.Archetype, Basin> pick = new EnumMap<>(BasinLayout.Archetype.class);
            for (int gx = -6; gx <= 6 && pick.size() < 4; gx++) for (int gz = -6; gz <= 6 && pick.size() < 4; gz++) {
                Basin b = Basin.cell(seed, gx, gz);
                pick.putIfAbsent(BasinLayout.of(seed, b).type, b);
            }
            int col = 0;
            for (Basin b : pick.values()) {
                for (int row = 0; row < 2; row++) {
                    File f = new File(out, "sheet_" + col + "_" + row + ".png");
                    render(seed, b, f, row == 1);
                    Image img = ImageIO.read(f).getScaledInstance(600, 600, Image.SCALE_SMOOTH);
                    sheet.getGraphics().drawImage(img, col * 600, row * 600, null);
                }
                col++;
            }
            ImageIO.write(sheet, "png", new File(out, "contact_" + seed + ".png"));
            return;
        }
        if (args[2].equals("stats")) {
            Map<BasinLayout.Archetype, Integer> count = new EnumMap<>(BasinLayout.Archetype.class);
            double maxExtent = 0, maxTree = 0;
            int shrunk = 0;
            long t0 = System.nanoTime();
            for (int gx = -10; gx <= 10; gx++) for (int gz = -10; gz <= 10; gz++) {
                BasinLayout l = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
                count.merge(l.type, 1, Integer::sum);
                maxExtent = Math.max(maxExtent, l.extent);
                TreeShape t = l.tree();
                Basin b = l.basin;
                maxTree = Math.max(maxTree, Math.max(Math.max(Math.abs(t.minX - b.x()), Math.abs(t.maxX - b.x())), Math.max(Math.abs(t.minZ - b.z()), Math.abs(t.maxZ - b.z()))));
            }
            System.out.printf(Locale.ROOT, "%s maxExtent=%.0f maxTreeAxis=%.0f build %.1f ms/basin%n", count, maxExtent, maxTree, (System.nanoTime() - t0) / 1e6 / 441);
            return;
        }
        int count = Integer.parseInt(args[2]);
        int done = 0;
        for (int gx = -3; gx <= 3 && done < count; gx++)
            for (int gz = -3; gz <= 3 && done < count; gz++) {
                Basin b = Basin.cell(seed, gx, gz);
                render(seed, b, new File(out, "basin_" + seed + "_" + gx + "_" + gz + (ocean ? "_ocean" : "") + ".png"), ocean);
                done++;
            }
    }

    static int fakeTop(long seed, int x, int z, boolean ocean) {
        if (ocean) return 62;
        return (int) Math.round(70 + 9 * Noise.fbm(seed + 999, x, z, 300, 3));
    }

    static void render(long seed, Basin b, File file, boolean ocean) throws Exception {
        long t0 = System.nanoTime();
        BasinLayout L = BasinLayout.of(seed, b);
        int sea = 63;
        int[] ys = new int[N * N], water = new int[N * N];
        Terrain.Kind[] kinds = new Terrain.Kind[N * N];
        boolean[] path = new boolean[N * N];
        IntStream.range(0, N).parallel().forEach(i -> {
            Terrain.Column c = new Terrain.Column();
            for (int j = 0; j < N; j++) {
                int x = b.x() - R + i, z = b.z() - R + j;
                int top = fakeTop(seed, x, z, ocean);
                Terrain.plan(L, x, z, top, sea, c);
                ys[i * N + j] = c.y;
                water[i * N + j] = c.water;
                kinds[i * N + j] = c.kind;
                path[i * N + j] = c.path;
            }
        });
        long t1 = System.nanoTime();

        // checks
        int leaks = 0, maxDist = 0, sources = 0, sheets = 0, trench = 0;
        for (int i = 1; i < N - 1; i++) for (int j = 1; j < N - 1; j++) {
            int k = i * N + j;
            if (kinds[k] != Terrain.Kind.UNTOUCHED) maxDist = Math.max(maxDist, (int) Math.hypot(i - R, j - R));
            if (water[k] == Terrain.NONE) continue;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int n = (i + d[0]) * N + j + d[1];
                if (water[n] == water[k]) continue;
                if (ys[n] < water[k]) leaks++;
            }
        }
        List<int[]> fall = new ArrayList<>();
        for (int i = (int) (L.wfX - b.x() + R) - 6; i <= (int) (L.wfX - b.x() + R) + 6; i++)
            for (int j = (int) (L.wfZ - b.z() + R) - 6; j <= (int) (L.wfZ - b.z() + R) + 6; j++) {
                int w = Terrain.waterfall(L, b.x() - R + i, b.z() - R + j);
                if (w == 1) sources++;
                if (w == 2) { sheets++; if (water[i * N + j] == Terrain.NONE) trench++; }
                if (w != 0) fall.add(new int[] {i, j, w});
            }
        int vi = (int) Math.floor(L.viewX) - b.x() + R, vj = (int) Math.floor(L.viewZ) - b.z() + R;
        String viewKind = vi >= 0 && vi < N && vj >= 0 && vj < N ? kinds[vi * N + vj] + " y=" + ys[vi * N + vj] + " expect " + (L.viewY - 1) : "out";
        TreeShape tree = L.tree();
        System.out.printf(Locale.ROOT, "%s %d,%d %s waterY=%d extent=%.0f maxEdit=%d leaks=%d fallSrc=%d sheet=%d sheetDry=%d pools=%d ramps=%d creekPts=%d view=%s dist=%.0f limbs=%d crowns=%d treeBox=%d..%d,%d..%d  plan %.1fs%n",
            file.getName(), b.gridX(), b.gridZ(), L.type, L.waterY, L.extent, maxDist, leaks, sources, sheets, trench, L.pools.size(), L.ramps.size(),
            L.creek == null ? 0 : L.creek.n, viewKind, Math.hypot(L.viewX - L.treeX, L.viewZ - L.treeZ), tree.limbs.size(), tree.crowns.size(),
            tree.minX - (int) L.treeX, tree.maxX - (int) L.treeX, tree.minZ - (int) L.treeZ, tree.maxZ - (int) L.treeZ, (t1 - t0) / 1e9);

        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) {
            int k = i * N + j;
            int y = ys[k];
            int yE = i < N - 1 ? ys[k + N] : y, yS = j < N - 1 ? ys[k + 1] : y, yW = i > 0 ? ys[k - N] : y, yN = j > 0 ? ys[k - 1] : y;
            int drop = y - Math.min(Math.min(yE, yW), Math.min(yS, yN));
            double shade = Noise.clamp(1 + ((yW - yE) + (yN - yS)) * .08, .45, 1.4);
            Color col;
            switch (kinds[k]) {
                case UNTOUCHED -> col = new Color(40, 80 + (int) Noise.clamp((y - 60) * 2, 0, 60), 40);
                case FLOOR -> col = path[k] ? new Color(170, 140, 90) : new Color(110, 175 - (y - L.waterY) * 6, 70);
                case BAND -> col = path[k] && drop <= 1 ? new Color(170, 140, 90) : drop >= 3
                    ? (L.style == BasinLayout.CliffStyle.TERRACOTTA ? new Color(170, 90, 50) : new Color(130, 130, 130))
                    : new Color(90, 150, 60);
                case OUTER, SPINE -> col = drop >= 3 ? new Color(120, 120, 115) : new Color(80, 130, 70);
                case WATER -> col = new Color(40, 100, 210);
                case FORD -> col = new Color(150, 150, 150);
                default -> col = Color.MAGENTA;
            }
            if (ocean && kinds[k] == Terrain.Kind.UNTOUCHED) col = new Color(20, 50, 120);
            img.setRGB(i, j, scale(col, shade));
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double tx = L.treeX - b.x() + R, tz = L.treeZ - b.z() + R;
        g.setColor(new Color(0, 60, 0, 70));
        for (TreeShape.Crown c : tree.crowns)
            g.fill(new java.awt.geom.Ellipse2D.Double(c.x() - b.x() + R - c.w(), c.z() - b.z() + R - c.w(), 2 * c.w(), 2 * c.w()));
        for (TreeShape.Limb l : tree.limbs) {
            if (l.part() == TreeShape.Part.BRANCH) continue;
            g.setColor(l.part() == TreeShape.Part.GATE ? new Color(255, 170, 40) : new Color(100, 60, 30));
            g.setStroke(new BasicStroke((float) Math.max(2, (l.ra() + l.rb()))));
            g.draw(new java.awt.geom.Line2D.Double(l.ax() - b.x() + R, l.az() - b.z() + R, l.ax() + l.vx() - b.x() + R, l.az() + l.vz() - b.z() + R));
        }
        g.setColor(new Color(90, 50, 20));
        g.fill(new java.awt.geom.Ellipse2D.Double(tx - TreeShape.TRUNK_R, tz - TreeShape.TRUNK_R, 2 * TreeShape.TRUNK_R, 2 * TreeShape.TRUNK_R));
        g.setStroke(new BasicStroke(3));
        g.setColor(Color.YELLOW);
        for (BasinLayout.Ramp rp : L.ramps)
            g.draw(new java.awt.geom.Line2D.Double(rp.ax() - b.x() + R, rp.az() - b.z() + R, rp.ax() + rp.dx() - b.x() + R, rp.az() + rp.dz() - b.z() + R));
        for (int[] f : fall) { g.setColor(f[2] == 1 ? Color.MAGENTA : Color.CYAN); g.fillRect(f[0] - 1, f[1] - 1, 3, 3); }
        g.setColor(Color.RED);
        double vx = L.viewX - b.x() + R, vz = L.viewZ - b.z() + R;
        g.fill(new java.awt.geom.Ellipse2D.Double(vx - 8, vz - 8, 16, 16));
        g.draw(new java.awt.geom.Line2D.Double(vx, vz, vx - Math.sin(Math.toRadians(L.viewYaw)) * 60, vz + Math.cos(Math.toRadians(L.viewYaw)) * 60));
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 28));
        g.drawString(L.type + "  waterY " + L.waterY + "  leaks " + leaks, 20, 40);
        g.drawRect(0, 0, N - 1, N - 1);
        g.dispose();
        ImageIO.write(img, "png", file);
    }

    static int scale(Color c, double s) {
        return new Color((int) Noise.clamp(c.getRed() * s, 0, 255), (int) Noise.clamp(c.getGreen() * s, 0, 255), (int) Noise.clamp(c.getBlue() * s, 0, 255)).getRGB();
    }
}
