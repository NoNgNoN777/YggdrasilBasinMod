package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Checks each Heartwood plan against the basin's real Canopy Walk, as a player meets it: every chest, fight room and the
 * vault reachable on foot; the root door really closing the way; secret chests behind their curtains; the maze walls
 * standing. Arguments: number of seeds, seed of the seed list. Exits 1 on any failure.
 */
public class HeartwoodWalkCheck {
    static final int R = 100;
    static HeartwoodPlan.Kind[] grid; static boolean[] wood; static boolean[] walkSolid; static int x0, y0, z0, n = 2 * R + 1, ny = 190, base;
    static int id(int x, int y, int z) { return ((y - y0) * n + z - z0) * n + x - x0; }
    static boolean in(int x, int y, int z) { return x >= x0 && x < x0 + n && z >= z0 && z < z0 + n && y >= y0 && y < y0 + ny; }
    static boolean secretOpen, doorOpen; static int ceiling = Integer.MAX_VALUE; static Set<Long> door = new HashSet<>();

    static boolean free(int x, int y, int z) {
        if (!in(x, y, z)) return false;
        int i = id(x, y, z);
        if (walkSolid[i]) return false;
        if (door.contains(BlockPos.asLong(x, y, z))) return doorOpen;
        if (y > ceiling) return false;
        var k = grid[i];
        if (k == null) return !wood[i] && y > base;
        return switch (k) {
            case AIR, FENCE_GATE, MOSS_CARPET, COBWEB, HANGING_ROOTS, STONE_BUTTON, WOOD_BUTTON, BANNER -> true;
            case MANGROVE_ROOTS -> secretOpen;
            default -> false;
        };
    }
    static boolean solid(int x, int y, int z) {
        if (!in(x, y, z)) return false;
        int i = id(x, y, z);
        if (walkSolid[i]) return true;
        var k = grid[i];
        if (k == null) return wood[i] || y <= base;
        return switch (k) {
            case AIR, FENCE_GATE, MOSS_CARPET, COBWEB, HANGING_ROOTS, STONE_BUTTON, WOOD_BUTTON, BANNER, BUBBLE_COLUMN, MANGROVE_ROOTS, COMPARATOR, REPEATER, REDSTONE_WIRE -> false;
            default -> true;
        };
    }
    static boolean stand(int x, int y, int z) { return free(x, y, z) && free(x, y + 1, z) && solid(x, y - 1, z); }

    static int[] walk(int sx, int sy, int sz) {
        int[] d = new int[n * n * ny]; Arrays.fill(d, -1);
        if (!in(sx, sy, sz) || !stand(sx, sy, sz)) return d;
        var q = new ArrayDeque<int[]>(); d[id(sx, sy, sz)] = 0; q.add(new int[] {sx, sy, sz});
        int[][] D = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            int[] p = q.poll(); int c = d[id(p[0], p[1], p[2])];
            for (int[] e : D) for (int k = 1; k >= -1; k--) {
                int x = p[0] + e[0], y = p[1] + k, z = p[2] + e[1];
                if (!in(x, y, z) || d[id(x, y, z)] >= 0 || !stand(x, y, z)) continue;
                if (k == 1 && !free(p[0], p[1] + 2, p[2]) || k == -1 && !free(x, y + 2, z)) continue;
                d[id(x, y, z)] = c + 1; q.add(new int[] {x, y, z});
            }
        }
        return d;
    }
    static int near(int[] d, int x, int y, int z) {
        int b = 1 << 30;
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) for (int h = -2; h <= 1; h++)
            if (in(x + i, y + h, z + j)) { int q = d[id(x + i, y + h, z + j)]; if (q >= 0) b = Math.min(b, q); }
        return b == 1 << 30 ? -1 : b;
    }
    static String s(List<Integer> l) { Collections.sort(l); return l.isEmpty() ? "-" : l.get(0) + "/" + l.get(l.size() / 2) + "/" + l.get(l.size() - 1); }

    public static void main(String[] a) {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        Map<String, Integer> bad = new TreeMap<>(); Map<String, String> ex = new TreeMap<>(); int basins = 0, walks = 0;
        List<Integer> way = new ArrayList<>(), ms = new ArrayList<>(), edits = new ArrayList<>(), common = new ArrayList<>(), fights = new ArrayList<>();
        int lightsFloor = 0, lights = 0; long wallTotal = 0, wallOpen = 0;
        for (long seed : new Random(Long.parseLong(a[1])).longs(Integer.parseInt(a[0])).toArray()) {
            BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
            for (int gx = -2; gx <= 2; gx++) for (int gz = -2; gz <= 2; gz++) {
                basins++;
                BasinLayout l = Basin.cell(seed, gx, gz).layout(seed); l.village(); TreeShape t = l.tree();
                CanopyWalk c = new CanopyWalk(l, t); HeartwoodPlan.Lookout look = null;
                if (c.lookoutCenter != null) { walks++; look = new HeartwoodPlan.Lookout(c.lookoutCenter.getX(), c.lookoutCenter.getY(), c.lookoutCenter.getZ(), c.entryFloor.getX(), c.entryFloor.getZ()); }
                long t0 = System.nanoTime(); HeartwoodPlan p = new HeartwoodPlan(l, t, look); ms.add((int) ((System.nanoTime() - t0) / 1_000_000)); edits.add(p.totalEdits);
                base = t.baseY; x0 = (int) Math.floor(l.treeX) - R; z0 = (int) Math.floor(l.treeZ) - R; y0 = base - 60;
                grid = new HeartwoodPlan.Kind[n * n * ny]; wood = new boolean[n * n * ny]; walkSolid = new boolean[n * n * ny];
                java.util.stream.IntStream.range(y0, y0 + ny).parallel().forEach(y -> { for (int z = z0; z < z0 + n; z++) for (int x = x0; x < x0 + n; x++) for (var m : t.limbs) if (m.contains(x, y, z)) { wood[id(x, y, z)] = true; break; } });
                for (long key : p.touchedChunkKeys()) { int cx = (int) (key >> 32), cz = (int) key; for (long e : p.editsInChunk(cx, cz)) { int x = cx * 16 + HeartwoodPlan.editLocalX(e), y = HeartwoodPlan.editY(e), z = cz * 16 + HeartwoodPlan.editLocalZ(e); if (in(x, y, z)) grid[id(x, y, z)] = HeartwoodPlan.editKind(e); } }
                Set<String> b = new TreeSet<>();
                // The walk is drawn afterwards and wins wherever the two meet, except at the planned opening.
                if (look != null) for (var writes : c.chunks.values()) for (var w : writes) {
                    BlockPos q = w.getKey(); if (p.isCanopyOpening(q.getX(), q.getY(), q.getZ()) || !in(q.getX(), q.getY(), q.getZ())) continue;
                    BlockState st = w.getValue(); int i = id(q.getX(), q.getY(), q.getZ());
                    if (grid[i] != null && !st.isAir() && grid[i] != HeartwoodPlan.Kind.PLANKS) b.add("walk block lands in " + (q.getY() < base + 20 ? "root door passage" : "lookout passage"));
                    grid[i] = st.isAir() ? HeartwoodPlan.Kind.AIR : null;
                    walkSolid[i] = !st.isAir() && !st.is(Blocks.HANGING_ROOTS);
                }
                door.clear();
                int ux = HeartwoodPlan.DX[p.rootDoorOutDir], uz = HeartwoodPlan.DZ[p.rootDoorOutDir];
                for (int dr = 0; dr >= -2; dr--) {
                    door.add(BlockPos.asLong(p.rootDoorX + ux * dr, p.rootDoorY, p.rootDoorZ + uz * dr));
                    door.add(BlockPos.asLong(p.rootDoorX + ux * dr, p.rootDoorY + 1, p.rootDoorZ + uz * dr));
                }
                // Outside the flush root door, straight past the outer bark along the door axis.
                int ox = p.rootDoorX + ux * 2, oz = p.rootDoorZ + uz * 2, oy = base + 1;
                doorOpen = false; secretOpen = false;
                // The door checks stay on the hall floor: climbing the walk and coming down the stairs is not a way around it.
                ceiling = base + 8;
                int[] closed = walk(ox, oy, oz); if (closed.length > 0 && !stand(ox, oy, oz)) b.add("no standing room outside root door");
                doorOpen = true; int[] open = walk(ox, oy, oz);
                int hx = (int) Math.floor(l.treeX), hz = (int) Math.floor(l.treeZ); boolean inHub = false, sneaks = false;
                for (int i = -12; i <= 12; i++) for (int j = -12; j <= 12; j++) { int q = id(hx + i, base + 1, hz + j); if (Math.hypot(i, j) < 11 && grid[q] == HeartwoodPlan.Kind.AIR) { if (open[q] >= 0) inHub = true; if (closed[q] >= 0) sneaks = true; } }
                if (stand(ox, oy, oz)) { if (!inHub) b.add("root door open but hall not reached"); if (sneaks) b.add("closed root door can be walked around"); }
                doorOpen = false; ceiling = Integer.MAX_VALUE;
                int sx = p.startX, sy = p.startY, sz = p.startZ; int[] d = walk(sx, sy, sz);
                if (d[id(sx, sy, sz)] < 0) b.add("cannot stand at start " + (look != null ? "(lookout)" : "(lift)"));
                int v = near(d, p.vaultX, p.vaultY, p.vaultZ); if (v < 0) b.add("vault not reached"); else way.add(v);
                secretOpen = true; int[] broken = walk(sx, sy, sz); secretOpen = false;
                if (look == null) {
                    boolean guided = false;
                    for (int z = z0; z < z0 + n && !guided; z++) for (int x = x0; x < x0 + n; x++) if (grid[id(x, base + 96, z)] == HeartwoodPlan.Kind.GUIDE_LIGHT) { guided = true; break; }
                    if (!guided) b.add("floor 1 has no guide lights");
                }
                int com = 0, fi = 0, sec = 0;
                for (var f : p.features) switch (f.kind()) {
                    case CHEST_KEY -> { if (near(d, f.x(), f.y(), f.z()) < 0) b.add("key chest not reached"); }
                    case CHEST_COMMON -> { com++; if (near(d, f.x(), f.y(), f.z()) < 0) b.add("common chest not reached"); }
                    case CHEST_SECRET -> { sec++; boolean leak = false; for (int[] q : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (in(f.x() + q[0], f.y(), f.z() + q[1]) && d[id(f.x() + q[0], f.y(), f.z() + q[1])] >= 0) leak = true; if (leak) b.add("secret chest reachable without breaking the curtain");
                        boolean entered = false; for (int[] q : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (in(f.x() + q[0], f.y(), f.z() + q[1]) && broken[id(f.x() + q[0], f.y(), f.z() + q[1])] >= 0) entered = true;
                        if (!entered) b.add("secret chest not reachable after breaking the curtain"); }
                    case SPAWNER_DRY, SPAWNER_SAP, SPAWNER_SUBROOT -> { fi++; if (near(d, f.x(), f.y(), f.z()) < 0) b.add("fight room not reached"); }
                    default -> { }
                }
                if (Boolean.getBoolean("heartwood.debug") && !b.isEmpty()) {
                    StringBuilder sb = new StringBuilder(seed + "/" + gx + "/" + gz + " lookout=" + (look != null) + " reached per floor:");
                    for (int f = 0; f < 10; f++) {
                        int y = base + 96 - 16 * f + 1, all = 0, got = 0;
                        for (int z = z0; z < z0 + n; z++) for (int x = x0; x < x0 + n; x++)
                            if (grid[id(x, y, z)] == HeartwoodPlan.Kind.AIR && wood[id(x, y, z)] && stand(x, y, z)) { all++; if (d[id(x, y, z)] >= 0) got++; }
                        sb.append(' ').append(all == 0 ? 0 : 100 * got / all).append('%');
                    }
                    System.out.println(sb);
                }
                common.add(com); fights.add(fi); if (sec != 3) b.add("secret count " + sec);
                int walls = 0, open2 = 0;
                for (int[] q : p.wallProbes) { walls++; if (in(q[0], q[1], q[2]) && free(q[0], q[1], q[2])) open2++; }
                wallTotal += walls; wallOpen += open2;
                if (open2 > Math.max(2, walls / 20)) b.add("maze walls missing");
                // Holes in the bark: an interior air block touching the open air outside the two entrances.
                int holes = 0;
                for (int y = y0 + 1; y < y0 + ny - 1; y++) for (int z = z0 + 1; z < z0 + n - 1; z++) for (int x = x0 + 1; x < x0 + n - 1; x++) {
                    var k = grid[id(x, y, z)]; if (k == null) continue;
                    if (k == HeartwoodPlan.Kind.SHROOMLIGHT || k == HeartwoodPlan.Kind.FROGLIGHT) { lights++; var up = grid[id(x, y + 1, z)]; if (up == HeartwoodPlan.Kind.AIR) lightsFloor++; }
                    if (k != HeartwoodPlan.Kind.AIR || !wood[id(x, y, z)]) continue;
                    if (Math.hypot(x - p.rootDoorX, z - p.rootDoorZ) < 8 && y < base + 8) continue;
                    if (look != null && y >= look.y() && y <= look.y() + 4) continue;
                    for (int[] q : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) { int i = id(x + q[0], y + q[1], z + q[2]); if (grid[i] == null && !wood[i] && !walkSolid[i] && y > base) holes++; }
                }
                if (holes > 0) b.add("hole in the bark");
                for (String k : b) { bad.merge(k, 1, Integer::sum); ex.putIfAbsent(k, seed + "/" + gx + "/" + gz); }
            }
        }
        System.out.println("maze walls " + wallTotal + ", missing " + wallOpen);
        System.out.println("basins " + basins + " with lookout " + walks);
        bad.forEach((k, v) -> System.out.println("  " + v + " x " + k + "   e.g. " + ex.get(k)));
        System.out.println("start->vault " + s(way) + " plan ms " + s(ms) + " edits " + s(edits) + " common chests " + s(common) + " fight rooms " + s(fights) + " lights per tree " + lights / basins + " of them in floors " + lightsFloor / basins);
        System.exit(bad.isEmpty() ? 0 : 1);
    }
}
