package forest.yggdrasil;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Offline checks and top-down renders of basin layouts. Not part of the mod.
 *   java -cp out forest.yggdrasil.Preview SEED OUTDIR stats        layout checks over 21 x 21 cells
 *   java -cp out forest.yggdrasil.Preview SEED OUTDIR sheet        one render per type x cliff style, land and sea
 *   java -cp out forest.yggdrasil.Preview SEED OUTDIR COUNT [ocean] renders of the first COUNT basins
 */
public final class Preview {
    static final int R = 1560, STEP = 2, N = 2 * R / STEP;

    public static void main(String[] args) throws Exception {
        long seed = Long.parseLong(args[0]);
        File out = new File(args[1]);
        out.mkdirs();
        FAKE = fakeBiomes(seed);
        BasinLayout.useRules(VillageSite.Rules.fromProperty());
        BasinLayout.useBiomes(seed, FAKE);
        if (args[2].equals("stats")) { stats(seed); return; }
        if (args[2].equals("at")) { at(seed, Integer.parseInt(args[3]), Integer.parseInt(args[4]), out); return; }
        if (args[2].equals("sheet")) { sheet(seed, out); return; }
        if (args[2].equals("centers")) { centers(seed, out); return; }
        boolean ocean = args.length > 3 && args[3].equals("ocean");
        int count = Integer.parseInt(args[2]), done = 0;
        for (int gx = -3; gx <= 3 && done < count; gx++)
            for (int gz = -3; gz <= 3 && done < count; gz++, done++)
                render(seed, Basin.cell(seed, gx, gz), new File(out, "basin_" + seed + "_" + gx + "_" + gz + (ocean ? "_ocean" : "") + ".png"), ocean);
    }

    /** Stand-in for the vanilla biome map: warped Voronoi patches about 640 blocks across. */
    static BasinLayout.Biomes FAKE;

    /** Stand-in for the vanilla biome map. Patch 6 plays the sea and patch 5 a river or beach. */
    static BasinLayout.Biomes fakeBiomes(long seed) {
        return new BasinLayout.Biomes() {
            @Override public int at(int x, int z) {
                double wx = x + 220 * Noise.fbm(seed + 301, x, z, 900, 2), wz = z + 220 * Noise.fbm(seed + 302, x, z, 900, 2);
                int cx = (int) Math.floor(wx / 640), cz = (int) Math.floor(wz / 640), best = 0;
                double bd = Double.MAX_VALUE;
                for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                    long h = Noise.hash(seed + 303, cx + i, cz + j);
                    double px = (cx + i + Noise.unit(h)) * 640, pz = (cz + j + Noise.unit(Noise.mix(h))) * 640;
                    double d = (px - wx) * (px - wx) + (pz - wz) * (pz - wz);
                    if (d < bd) { bd = d; best = (int) (h % 7); }
                }
                return best;
            }
            @Override public int water(int x, int z) {
                int id = Math.floorMod(at(x, z), 7);
                return id == 6 ? 2 : id == 5 ? 1 : 0;
            }
        };
    }

    /** Fake vanilla top: rolling land at Y=61..79, and the sea surface (62) over the fake sea patches. */
    static int fakeTop(long seed, int x, int z, boolean ocean) {
        if (ocean || FAKE != null && FAKE.water(x, z) == 2) return 62;
        return (int) Math.round(70 + 9 * Noise.fbm(seed + 999, x, z, 300, 3));
    }

    /** Layout-level checks over many basins: sizes, extents, feature counts, water containment around water. */
    static void stats(long seed) {
        Map<String, Integer> kinds = new TreeMap<>();
        double maxExtent = 0, maxTree = 0, minArea = 1e9, maxArea = 0, ms = 0;
        int n = 0, leaks = 0, badFalls = 0, fewFalls = 0, fewRamps = 0, badView = 0, brokenCreeks = 0, creekCount = 0, creekOnRamp = 0;
        double worstOut = 0;
        Map<Integer, Integer> seaWidths = new TreeMap<>();
        Map<String, Integer> sizes = new TreeMap<>();
        int walkSteps = 0, bridgeSteps = 0, boardwalks = 0, boardwalkLow = 0;
        int portDry = 0, portShallow = 0, portDrowned = 0, walkInSeaPool = 0, cutOff = 0, seaFalls = 0, seaFallsOpen = 0, logs = 0, limbs = 0, bridges = 0, boulders = 0, boulderBasins = 0, villages = 0, padBad = 0, decorInPad = 0, boxOutside = 0, villageRelief = 0, links = 0, pathGaps = 0, pathSteps = 0, docks = 0, dockDry = 0, rimPts = 0, rimFull = 0, rimWet = 0, rimCapped = 0, rimHigh = 0;
        double crestMax = 0;
        int radius = Integer.getInteger("preview.radius", 10);
        for (int gx = -radius; gx <= radius; gx++) for (int gz = -radius; gz <= radius; gz++) {
            long t0 = System.nanoTime();
            BasinLayout l = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
            TreeShape t = l.tree();
            ms += (System.nanoTime() - t0) / 1e6;
            n++;
            kinds.merge(l.typeName(), 1, Integer::sum);
            maxExtent = Math.max(maxExtent, l.extent);
            Basin b = l.basin;
            maxTree = Math.max(maxTree, Math.max(Math.max(Math.abs(t.minX - b.x()), Math.abs(t.maxX - b.x())), Math.max(Math.abs(t.minZ - b.z()), Math.abs(t.maxZ - b.z()))));
            double area = l.areaCells() * 256 / 1e6;
            minArea = Math.min(minArea, area);
            maxArea = Math.max(maxArea, area);
            if (l.falls.size() < 2) fewFalls++;
            if (l.ramps.size() < 2) fewRamps++;
            leaks += waterLeaks(l, false);
            for (BasinLayout.Fall f : l.falls) {
                int src = 0;
                for (int x = (int) f.x() - 6; x <= f.x() + 6; x++) for (int z = (int) f.z() - 6; z <= f.z() + 6; z++)
                    if (Terrain.waterfall(l, x, z) == 1) src++;
                if (src == 0) badFalls++;
            }
            Terrain.Column c = new Terrain.Column();
            for (BasinLayout.Polyline cr : l.creeks) {
                creekCount++;
                boolean broken = false, onRamp = false;
                for (int i = 0; i < cr.n; i++) {
                    int x = (int) Math.floor(cr.x[i]), z = (int) Math.floor(cr.z[i]);
                    worstOut = Math.max(worstOut, -l.inside(x + .5, z + .5));
                    Terrain.plan(l, x, z, fakeTop(l.seed, x, z, false), 63, c);
                    boolean wet = c.water != Terrain.NONE || c.kind == Terrain.Kind.FORD;
                    if (!wet) broken = true;
                    if (l.fan(x + .5, z + .5, 70, l.floorY(x, z)) > l.floorY(x, z) + 3) onRamp = true;
                }
                if (broken) brokenCreeks++;
                if (onRamp) creekOnRamp++;
            }
            cutOff += disconnectedFalls(l, false);
            if (l.seaFall != null) {
                seaFalls++;
                seaWidths.merge(l.seaWidth(), 1, Integer::sum);
                for (BasinLayout.Polyline w : l.walkways) for (int i = 0; i < w.n; i++) {
                    BasinLayout.Pool[] pool = new BasinLayout.Pool[1];
                    if (l.waterEdge(w.x[i], w.z[i], pool) >= 0 || pool[0] == null || !l.seaPools.contains(pool[0])) continue;
                    var at = new Terrain.Column();
                    Terrain.plan(l, (int) Math.floor(w.x[i]), (int) Math.floor(w.z[i]), 70, 63, at);
                    if (at.water != Terrain.NONE && at.deck == Terrain.NONE) walkInSeaPool++;
                }
                BasinLayout.Fall f = l.seaFall;
                if (FAKE.water((int) (f.x() - f.nx() * l.seaLen), (int) (f.z() - f.nz() * l.seaLen)) == 2) seaFallsOpen++;
            }
            for (BasinLayout.Log g : l.logs()) { if (g.wood() == BasinLayout.Log.BRIDGE) bridges++; else if (g.wood() < 0) limbs++; else logs++; }
            // Every walkway column by column: no step over one block, and no boardwalk over water that a boat cannot pass
            // under (3 blocks above the water, more than 5 blocks from the shore) when the rules raise them.
            VillageSite owner = l.village();
            for (BasinLayout.Polyline w : l.walkways) {
                int lastX = Integer.MIN_VALUE, lastZ = 0, lastTop = Terrain.NONE;
                boolean lastDeck = false;
                for (int i = 1; i < w.n; i++) {
                    int samples = Math.max(8, (int) Math.ceil(Math.max(Math.abs(w.x[i]-w.x[i-1]), Math.abs(w.z[i]-w.z[i-1]))));
                    for (int k = 0; k <= samples; k++) {
                        int px = (int) Math.floor(w.x[i - 1] + (w.x[i] - w.x[i - 1]) * k / samples), pz = (int) Math.floor(w.z[i - 1] + (w.z[i] - w.z[i - 1]) * k / samples);
                        if (px == lastX && pz == lastZ) continue;
                        Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
                        int top = c.walkTop();
                        boolean deck = c.deck != Terrain.NONE;
                        if (lastTop != Terrain.NONE && Math.abs(top - lastTop) > 1) {
                            boolean bridge = deck || lastDeck;
                            if (bridge) bridgeSteps++; else walkSteps++;
                            System.out.printf("STEP %s %d %s %d,%d,%d -> %d,%d,%d%n", BasinLayout.rules().id(), seed,
                                bridge ? "bridge" : "walk", lastX, lastTop, lastZ, px, top, pz);
                        }
                        lastDeck = deck;
                        lastX = px;
                        lastZ = pz;
                        lastTop = top;
                        if (c.kind == Terrain.Kind.WATER && c.water != Terrain.NONE && c.deck != Terrain.NONE) {
                            double e = l.waterEdge(px + .5, pz + .5, null);
                            if (owner != null) e = Math.min(e, owner.portEdge(px + .5, pz + .5));
                            if (e < -5 && c.deck < l.waterY + 3 && l.rules.riverNetwork()) boardwalkLow++;
                            if (e < 0) boardwalks++;
                    }
                    }
                }
            }
            VillageSite v = l.village();
            if (v != null) {
                villages++;
                villageRelief += v.relief;
                sizes.merge(v.size.name(), 1, Integer::sum);
                sizes.merge("bays", v.bays().size(), Integer::sum);
                int lim = (int) (v.a) + 1;
                for (int dx = -lim; dx <= lim; dx += 2) for (int dz = -lim; dz <= lim; dz += 2) {
                    int px = (int) v.x + dx, pz = (int) v.z + dz;
                    if (v.pad(px + .5, pz + .5) > v.a) continue;
                    Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
                    if (c.kind != Terrain.Kind.FLOOR || c.y != v.padY || c.water != Terrain.NONE) padBad++;
                }
                for (BasinLayout.Log g : l.logs()) for (int i = 0; i < g.len(); i++) {
                    int px = g.alongX() ? g.x() + i : g.x(), pz = g.alongX() ? g.z() : g.z() + i;
                    if (v.covers(px + .5, pz + .5, 0)) decorInPad++;
                }
                for (BasinLayout.Boulder bd : l.boulders()) if (v.covers(bd.x() + .5, bd.z() + .5, 0)) decorInPad++;
                for (BasinLayout.Polyline path : new BasinLayout.Polyline[] {v.link, v.dockPath}) {
                    if (path == null) continue;
                    if (path == v.link) links++;
                    for (int i = 1; i < path.n; i++) for (int k = 0; k <= 4; k++) {
                        int px = (int) Math.floor(path.x[i - 1] + (path.x[i] - path.x[i - 1]) * k / 4), pz = (int) Math.floor(path.z[i - 1] + (path.z[i] - path.z[i - 1]) * k / 4);
                        Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
                        // Every step of a path is dirt path, a bridge deck, or one of the walkway's own creek wades.
                        if (!c.path && c.deck == Terrain.NONE && l.walkDistance(px + .5, pz + .5) >= 2) pathGaps++;
                    }
                    // Heights along the centre line, pad to end, column by column: no step over one block either way.
                    // The dock path ends on the dock deck.
                    int lastX = Integer.MIN_VALUE, lastZ = 0, last = Terrain.NONE;
                    double ex = path.x[path.n - 1], ez = path.z[path.n - 1];
                    double[] gate = v.gate(ex, ez);
                    // Bell to gate along the arm street, then gate to the end.
                    double[][] legs = {{v.x + .5, v.z + .5, gate[0], gate[1]}, {gate[0], gate[1], ex, ez}};
                    for (double[] leg : legs) for (double d = 0, len = Math.hypot(leg[2] - leg[0], leg[3] - leg[1]); ; d = Math.min(len, d + .25)) {
                        int px = (int) Math.floor(leg[0] + (leg[2] - leg[0]) * d / len), pz = (int) Math.floor(leg[1] + (leg[3] - leg[1]) * d / len);
                        if (px != lastX || pz != lastZ) {
                            lastX = px;
                            lastZ = pz;
                            Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
                            int top = path == v.dockPath && px == v.dock.x() && pz == v.dock.z() ? l.waterY + 1 : c.walkTop();
                            if (last != Terrain.NONE && Math.abs(top - last) > 1) {
                                pathSteps++;
                                if (pathSteps <= 5) System.out.printf(Locale.ROOT, "  step %d -> %d at %d,%d (%s)%n", last, top, px, pz, l.center);
                            }
                            last = top;
                        }
                        if (d >= len) break;
                    }
                }
                // The port: pier columns over water two deep past the first block, open water beyond the head, walkways dry,
                // no decoration in it.
                for (int i = 2; i <= v.dock.length() + VillageSite.TURN; i++)
                    for (int w = i <= v.dock.length() ? -1 : -VillageSite.TURN / 2;
                         w <= (i <= v.dock.length() ? 1 : VillageSite.TURN / 2 - 1); w++) {
                    int px = v.dock.x() + v.dock.ax() * i - v.dock.az() * w, pz = v.dock.z() + v.dock.az() * i + v.dock.ax() * w;
                    Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
                    if (c.water == Terrain.NONE) portDry++;
                    else if (i > v.dock.length() && c.water - c.y < 2) portShallow++;
                    if (i > v.dock.length() && c.deck != Terrain.NONE)
                        throw new IllegalStateException("Bridge blocks boat turning area at " + px + "," + pz
                            + " seed " + seed + " dock " + v.dock.x() + "," + v.dock.z());
                }
                for (BasinLayout.Polyline path : l.walkways) for (int i = 0; i < path.n; i++) {
                    if (v.portEdge(path.x[i], path.z[i]) >= 0) continue;
                    Terrain.plan(l, (int) Math.floor(path.x[i]), (int) Math.floor(path.z[i]), 70, 63, c);
                    if (c.water != Terrain.NONE && c.water - c.y >= 2 && c.deck == Terrain.NONE) portDrowned++;
                }
                for (BasinLayout.Log g : l.logs()) for (int i = 0; i < g.len(); i++)
                    if (v.nearHarbour(g.alongX() ? g.x() + i : g.x(), g.alongX() ? g.z() : g.z() + i, -5)) decorInPad++;
                for (BasinLayout.Boulder bd : l.boulders()) if (v.nearHarbour(bd.x(), bd.z(), -5)) decorInPad++;
                if (v.dock != null) {
                    docks++;
                    for (int i = 1; i <= v.dock.length(); i++) {
                        int px = v.dock.x() + v.dock.ax() * i, pz = v.dock.z() + v.dock.az() * i;
                        Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
                        if (c.water == Terrain.NONE || c.water != l.waterY) dockDry++;
                    }
                }
                // The jigsaw box round a first piece up to 6 blocks off the corner must stay on the pad.
                for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
                    if (VillageSite.measure(sx * (v.size.reachAlong + 1), sz * (v.size.reachAcross + 1)) > v.a) boxOutside++;
            }
            boulders += l.boulders().size();
            if (!l.boulders().isEmpty()) boulderBasins++;
            // Ridge along the rim: every 16 blocks just outside the outline, how much of the wanted crest it gets.
            for (int x = (int) (b.x() - l.extent); x <= b.x() + l.extent; x += 16)
                for (int z = (int) (b.z() - l.extent); z <= b.z() + l.extent; z += 16) {
                    double u = l.inside(x + .5, z + .5);
                    if (u >= 0 || u < -3) continue;
                    int top = fakeTop(l.seed, x, z, false);
                    rimPts++;
                    double want = l.crestY(x, z, 63) - top, lift = l.bermLift(x + .5, z + .5, 0, top, 63);
                    crestMax = Math.max(crestMax, top + lift);
                    if (want <= 0) rimHigh++;
                    else if (l.bermCapped(x + .5, z + .5, 0, top, 63)) rimCapped++;
                    else if (lift < want * .5) rimWet++;
                    else rimFull++;
                }
            Terrain.plan(l, (int) Math.floor(l.viewX), (int) Math.floor(l.viewZ), 70, 63, c);
            if (c.kind != Terrain.Kind.FLOOR || c.y != l.viewY - 1) badView++;
        }
        System.out.printf(Locale.ROOT, "seed %d: %d basins %s%n  area %.2f..%.2f M blocks^2  maxExtent=%.0f (limit %.0f)  maxTreeAxis=%.0f (limit %d)%n"
                + "  waterLeaks=%d  fallsWithoutSpring=%d  basinsUnder2Falls=%d  basinsUnder2Ramps=%d  badViewpoints=%d  build %.1f ms/basin%n"
                + "  creeks=%d  brokenCreeks=%d (a centre point with no water)  creeksOverFans=%d  worstCreekOutside=%.1f blocks%n"
                + "  fallsNotReachingPond=%d (water-only side-by-side walk from each plunge pool)%n"
                + "  seaFalls=%d (channel ends in sea %d)  creekLogs=%d  limbs=%d  bridges=%d  boulders=%d in %d basins%n  villages=%d padColumnsBad=%d decorInPad=%d layoutCornersOffPad=%d meanRelief=%.1f%n  villageLinks=%d pathGaps=%d pathSteps=%d docks=%d dockColumnsWithoutWater=%d%n"
                + "  portDryColumns=" + portDry + " portShallowTurning=" + portShallow + " walkwaysDrownedByPort=" + portDrowned + "%n"
                + "  rules=" + BasinLayout.rules().id() + " townSizes=" + sizes + " walkwaySteps=" + walkSteps + " bridgeSteps=" + bridgeSteps + " boardwalkColumns=" + boardwalks + " boardwalkTooLow=" + boardwalkLow + "%n"
                + "  seaFallWidths=" + seaWidths + "  walkwayPointsDrownedByCurtainPools=" + walkInSeaPool + "%n"
                + "  rim points=%d: full ridge %.1f%%, faded by water %.1f%%, cut by region edge %.2f%%, ground already high %.1f%%, highest crest Y=%.0f%n",
            seed, n, kinds, minArea, maxArea, maxExtent, BasinLayout.MAX_EXTENT, maxTree, Basin.MARGIN, leaks, badFalls, fewFalls, fewRamps, badView, ms / n,
            creekCount, brokenCreeks, creekOnRamp, worstOut, cutOff, seaFalls, seaFallsOpen, logs, limbs, bridges, boulders, boulderBasins, villages, padBad, decorInPad, boxOutside, villages == 0 ? 0 : (double) villageRelief / villages, links, pathGaps, pathSteps, docks, dockDry,
            rimPts, 100.0 * rimFull / rimPts, 100.0 * rimWet / rimPts, 100.0 * rimCapped / rimPts, 100.0 * rimHigh / rimPts, crestMax);
    }

    /**
     * Water connectivity the way the game sees it: from each plunge pool, walk only through columns that hold water
     * and touch side by side, until the pond. Returns how many waterfalls never reach it.
     */
    static int disconnectedFalls(BasinLayout l, boolean ocean) {
        if (l.pools.size() <= l.falls.size()) return l.falls.size();
        BasinLayout.Pool pond = l.pools.get(l.falls.size());
        Map<Long, int[]> plan = new HashMap<>();
        Terrain.Column c = new Terrain.Column();
        int bad = 0;
        for (int k = 0; k < l.falls.size(); k++) {
            BasinLayout.Pool start = l.pools.get(k);
            ArrayDeque<Long> q = new ArrayDeque<>();
            Set<Long> seen = new HashSet<>();
            int startX = (int) Math.floor(start.x()), startZ = (int) Math.floor(start.z());
            if (get(plan, l, startX, startZ, c, ocean)[1] == Terrain.NONE) {
                bad++;
                continue;
            }
            long s = key(startX, startZ);
            q.add(s);
            seen.add(s);
            boolean reached = false;
            while (!q.isEmpty() && !reached && seen.size() < 3_000_000) {
                long cur = q.poll();
                int x = (int) (cur >> 32), z = (int) cur;
                if (Math.hypot(x + .5 - pond.x(), z + .5 - pond.z()) < pond.r()) { reached = true; break; }
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    long nk = key(x + d[0], z + d[1]);
                    if (seen.contains(nk)) continue;
                    if (get(plan, l, x + d[0], z + d[1], c, ocean)[1] == Terrain.NONE) continue;
                    seen.add(nk);
                    q.add(nk);
                }
            }
            if (!reached) bad++;
        }
        return bad;
    }

    /** Report and render the basin that owns a world position (for review cases such as X=-32520, Z=-27058). */
    static void at(long seed, int x, int z, File out) throws Exception {
        Basin b = Basin.at(seed, x, z);
        BasinLayout l = BasinLayout.of(seed, b);
        Terrain.Column c = new Terrain.Column();
        int broken = 0;
        double worst = 0;
        for (BasinLayout.Polyline cr : l.creeks) for (int i = 0; i < cr.n; i++) {
            int px = (int) Math.floor(cr.x[i]), pz = (int) Math.floor(cr.z[i]);
            worst = Math.max(worst, -l.inside(px + .5, pz + .5));
            Terrain.plan(l, px, pz, fakeTop(l.seed, px, pz, false), 63, c);
            if (c.water == Terrain.NONE && c.kind != Terrain.Kind.FORD) broken++;
        }
        Terrain.plan(l, x, z, fakeTop(l.seed, x, z, false), 63, c);
        System.out.printf(Locale.ROOT, "basin %d,%d at %d,%d: %s creeks=%d dryCreekPoints=%d worstOutside=%.1f fallsNotReachingPond=%d (land) %d (sea); column %d,%d kind=%s water=%s%n",
            b.gridX(), b.gridZ(), b.x(), b.z(), l.typeName(), l.creeks.size(), broken, worst, disconnectedFalls(l, false), disconnectedFalls(l, true),
            x, z, c.kind, c.water == Terrain.NONE ? "none" : c.water);
        render(seed, b, new File(out, "at_" + x + "_" + z + ".png"), false);
    }

    /** Water columns whose neighbour is dry ground lower than the water surface. Only scans around water. */
    static int waterLeaks(BasinLayout l, boolean ocean) {
        Set<Long> cols = new HashSet<>();
        for (BasinLayout.Polyline p : l.creeks) for (int i = 0; i < p.n; i++)
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) cols.add(key((int) Math.floor(p.x[i]) + dx, (int) Math.floor(p.z[i]) + dz));
        for (BasinLayout.Pool p : l.pools)
            for (int dx = (int) -p.r() - 3; dx <= p.r() + 3; dx++) for (int dz = (int) -p.r() - 3; dz <= p.r() + 3; dz++) cols.add(key((int) Math.floor(p.x()) + dx, (int) Math.floor(p.z()) + dz));
        VillageSite port = l.village();
        if (port != null) for (int i = 0; i < port.harbour.n; i++)
            for (int dx = -13; dx <= 13; dx++) for (int dz = -13; dz <= 13; dz++) cols.add(key((int) Math.floor(port.harbour.x[i]) + dx, (int) Math.floor(port.harbour.z[i]) + dz));
        // The whole sea channel, out to its mouth, with a margin on both sides.
        if (l.seaFall != null) {
            BasinLayout.Fall f = l.seaFall;
            double reach = f.half() * 1.5 + 8;
            for (double along = -34; along <= l.seaLen + 6; along += .7) for (double side = -reach; side <= reach; side += .7)
                cols.add(key((int) Math.floor(f.x() - f.nx() * along - f.nz() * side), (int) Math.floor(f.z() - f.nz() * along + f.nx() * side)));
        }
        if (l.lakeR > 0 && lakeChecks.getAndDecrement() > 0) {
            int rad = (int) (l.lakeR + l.lakeNoise + 20);
            for (int dx = -rad; dx <= rad; dx++) for (int dz = -rad; dz <= rad; dz++)
                if (dx * dx + dz * dz <= rad * rad) cols.add(key((int) Math.floor(l.treeX) + dx, (int) Math.floor(l.treeZ) + dz));
        }
        Map<Long, int[]> plan = new HashMap<>();
        Terrain.Column c = new Terrain.Column();
        int leaks = 0;
        for (long k : cols) {
            int x = (int) (k >> 32), z = (int) k;
            int[] me = get(plan, l, x, z, c, ocean);
            if (me[1] == Terrain.NONE) continue;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int[] nb = get(plan, l, x + d[0], z + d[1], c, ocean);
                // Water over the lip into a falling-sheet column is the waterfall itself (the sea fall's notch).
                if (nb[1] != me[1] && nb[0] < me[1] && !seaSheet(l, x + d[0], z + d[1])) leaks++;
            }
        }
        return leaks;
    }

    /** A falling-sheet column of the sea waterfall: the notch water pours into it on purpose. */
    static boolean seaSheet(BasinLayout l, int x, int z) {
        BasinLayout.Fall f = l.seaFall;
        return f != null && Math.hypot(x + .5 - f.x(), z + .5 - f.z()) < f.half() + 6 && Terrain.waterfall(l, x, z) == 2;
    }

    /** Full lake scans are slow; only the first few lake basins of a stats run get one. */
    static final java.util.concurrent.atomic.AtomicInteger lakeChecks = new java.util.concurrent.atomic.AtomicInteger(30);

    static long key(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    static int[] get(Map<Long, int[]> plan, BasinLayout l, int x, int z, Terrain.Column c, boolean ocean) {
        return plan.computeIfAbsent(key(x, z), k -> {
            Terrain.plan(l, x, z, fakeTop(l.seed, x, z, ocean), 63, c);
            return new int[] {c.y, c.water};
        });
    }

    /** One render per centre type (land), cropped around the tree, on a 3 x 2 sheet. */
    static void centers(long seed, File out) throws Exception {
        Map<BasinLayout.Center, Basin> pick = new EnumMap<>(BasinLayout.Center.class);
        for (int gx = -8; gx <= 8; gx++) for (int gz = -8; gz <= 8; gz++) {
            Basin b = Basin.cell(seed, gx, gz);
            pick.putIfAbsent(BasinLayout.of(seed, b).center, b);
        }
        int s = 700;
        BufferedImage sheet = new BufferedImage(3 * s, 2 * s, BufferedImage.TYPE_INT_RGB);
        int k = 0;
        for (Basin b : pick.values()) {
            File f = new File(out, "center_" + k + ".png");
            render(seed, b, f, false);
            BasinLayout l = BasinLayout.of(seed, b);
            BufferedImage img = ImageIO.read(f);
            int cx = (int) ((l.treeX - b.x() + R) / STEP), cz = (int) ((l.treeZ - b.z() + R) / STEP), half = 300;
            int x0 = Math.max(0, Math.min(N - 2 * half, cx - half)), z0 = Math.max(0, Math.min(N - 2 * half, cz - half));
            Graphics2D g = sheet.createGraphics();
            g.drawImage(img.getSubimage(x0, z0, 2 * half, 2 * half).getScaledInstance(s, s, Image.SCALE_SMOOTH), (k % 3) * s, (k / 3) * s, null);
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, 24));
            g.drawString(l.typeName(), (k % 3) * s + 12, (k / 3) * s + 30);
            g.dispose();
            k++;
        }
        ImageIO.write(sheet, "png", new File(out, "centers_" + seed + ".png"));
    }

    static void sheet(long seed, File out) throws Exception {
        Map<String, Basin> pick = new TreeMap<>();
        for (int gx = -8; gx <= 8 && pick.size() < 4; gx++) for (int gz = -8; gz <= 8 && pick.size() < 4; gz++) {
            Basin b = Basin.cell(seed, gx, gz);
            pick.putIfAbsent(BasinLayout.of(seed, b).typeName(), b);
        }
        int s = 700;
        BufferedImage sheet = new BufferedImage(pick.size() * s, 2 * s, BufferedImage.TYPE_INT_RGB);
        int col = 0;
        for (Basin b : pick.values()) {
            for (int row = 0; row < 2; row++) {
                File f = new File(out, "sheet_" + col + "_" + row + ".png");
                render(seed, b, f, row == 1);
                sheet.getGraphics().drawImage(ImageIO.read(f).getScaledInstance(s, s, Image.SCALE_SMOOTH), col * s, row * s, null);
            }
            col++;
        }
        ImageIO.write(sheet, "png", new File(out, "contact_" + seed + ".png"));
    }

    static void render(long seed, Basin b, File file, boolean ocean) throws Exception {
        BasinLayout L = BasinLayout.of(seed, b);
        int[] ys = new int[N * N], water = new int[N * N];
        Terrain.Kind[] kinds = new Terrain.Kind[N * N];
        boolean[] path = new boolean[N * N];
        IntStream.range(0, N).parallel().forEach(i -> {
            Terrain.Column c = new Terrain.Column();
            for (int j = 0; j < N; j++) {
                int x = b.x() - R + i * STEP, z = b.z() - R + j * STEP;
                Terrain.plan(L, x, z, fakeTop(L.seed, x, z, ocean), 63, c);
                ys[i * N + j] = c.y; water[i * N + j] = c.water; kinds[i * N + j] = c.kind; path[i * N + j] = c.path;
            }
        });
        int leaks = waterLeaks(L, ocean);
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) {
            int k = i * N + j, y = ys[k];
            int yE = i < N - 1 ? ys[k + N] : y, yS = j < N - 1 ? ys[k + 1] : y, yW = i > 0 ? ys[k - N] : y, yN = j > 0 ? ys[k - 1] : y;
            int drop = (y - Math.min(Math.min(yE, yW), Math.min(yS, yN))) / STEP;
            double shade = Noise.clamp(1 + ((yW - yE) + (yN - yS)) * .05, .45, 1.4);
            Color col = switch (kinds[k]) {
                case UNTOUCHED -> ocean ? new Color(20, 50, 120) : new Color(40, 80 + (int) Noise.clamp((y - 60) * 2, 0, 60), 40);
                case FLOOR -> path[k] ? new Color(170, 140, 90) : new Color(110, 175 - (y - L.waterY) * 6, 70);
                case BAND -> path[k] && drop <= 1 ? new Color(170, 140, 90) : drop >= 3
                    ? (L.style == BasinLayout.CliffStyle.TERRACOTTA ? new Color(170, 90, 50) : new Color(130, 130, 130)) : new Color(90, 150, 60);
                case OUTER, SPINE -> drop >= 3 ? new Color(120, 120, 115) : new Color(80, 130, 70);
                case BERM -> drop >= 3 ? new Color(150, 140, 120) : new Color(120 + (int) Noise.clamp((y - 70) * 4, 0, 90), 150, 70);
                case WATER -> new Color(40, 100, 210);
                case FORD -> new Color(150, 150, 150);
            };
            img.setRGB(i, j, new Color((int) Noise.clamp(col.getRed() * shade, 0, 255), (int) Noise.clamp(col.getGreen() * shade, 0, 255), (int) Noise.clamp(col.getBlue() * shade, 0, 255)).getRGB());
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        TreeShape tree = L.tree();
        double sx = 1.0 / STEP;
        java.util.function.DoubleUnaryOperator X = v -> (v - b.x() + R) * sx, Z = v -> (v - b.z() + R) * sx;
        g.setColor(new Color(0, 60, 0, 70));
        for (TreeShape.Crown c : tree.crowns) g.fill(new Ellipse2D.Double(X.applyAsDouble(c.x() - c.w()), Z.applyAsDouble(c.z() - c.w()), 2 * c.w() * sx, 2 * c.w() * sx));
        for (TreeShape.Limb l : tree.limbs) {
            if (l.part() == TreeShape.Part.BRANCH) continue;
            g.setColor(l.part() == TreeShape.Part.GATE ? new Color(255, 170, 40) : new Color(100, 60, 30));
            g.setStroke(new BasicStroke((float) Math.max(1.5, (l.ra() + l.rb()) * sx)));
            g.draw(new Line2D.Double(X.applyAsDouble(l.ax()), Z.applyAsDouble(l.az()), X.applyAsDouble(l.ax() + l.vx()), Z.applyAsDouble(l.az() + l.vz())));
        }
        g.setStroke(new BasicStroke(3));
        g.setColor(Color.YELLOW);
        for (BasinLayout.Ramp rp : L.ramps) g.draw(new Line2D.Double(X.applyAsDouble(rp.ax()), Z.applyAsDouble(rp.az()), X.applyAsDouble(rp.ax() + rp.dx()), Z.applyAsDouble(rp.az() + rp.dz())));
        g.setColor(Color.MAGENTA);
        for (BasinLayout.Fall f : L.falls) {
            double r = f.sea() ? 10 : 6;
            g.fill(new Ellipse2D.Double(X.applyAsDouble(f.x()) - r, Z.applyAsDouble(f.z()) - r, 2 * r, 2 * r));
        }
        g.setColor(new Color(90, 50, 20));
        g.setStroke(new BasicStroke(4));
        for (BasinLayout.Log lg : L.logs()) {
            double ex = lg.x() + (lg.alongX() ? lg.len() : lg.rows()), ez = lg.z() + (lg.alongX() ? lg.rows() : lg.len());
            g.draw(new Line2D.Double(X.applyAsDouble(lg.x()), Z.applyAsDouble(lg.z()), X.applyAsDouble(ex), Z.applyAsDouble(ez)));
        }
        g.setStroke(new BasicStroke(3));
        g.setColor(Color.RED);
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.viewX) - 7, Z.applyAsDouble(L.viewZ) - 7, 14, 14));
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 26));
        g.drawString(L.typeName() + "  " + String.format(Locale.ROOT, "%.1f", L.areaCells() * 256 / 1e6) + "M blocks²  falls " + L.falls.size() + "  ramps " + L.ramps.size() + "  leaks " + leaks, 16, 36);
        g.fillRect(16, N - 40, (int) (500 * sx), 8);
        g.drawString("500 blocks", 16, N - 50);
        g.dispose();
        ImageIO.write(img, "png", file);
        System.out.println(file.getName() + " " + L.typeName() + " leaks=" + leaks + " falls=" + L.falls.size() + " ramps=" + L.ramps.size() + " creeks=" + L.creeks.size());
    }
}
