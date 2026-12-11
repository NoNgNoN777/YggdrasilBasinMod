package forest.yggdrasil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;

/**
 * Dependency-free Layer 1 baseline check: verifies pure planner formulas on identical
 * simulated-biome inputs (Preview.fakeBiomes) across the 5 core seeds, both town rule sets
 * (0.8.2 LEGACY and 0.9.4 TOWNS), positive/negative coordinates, chunk borders,
 * Generate Structures on/off, and A -> B -> A world-context switching.
 *
 * Usage:
 *   PlannerBaselineCheck --generate <outFile>
 *   PlannerBaselineCheck --verify <fixtureFile>
 */
public final class PlannerBaselineCheck {
    static final long[] SEEDS = {
        12345L,
        42L,
        9876L,
        2715643205197661502L,
        -5956141534498808409L
    };
    static final int RADIUS = 2; // 5x5 = 25 basins per seed, 125 basins total

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.ROOT);
        if (args.length != 2 || (!args[0].equals("--generate") && !args[0].equals("--verify"))) {
            System.err.println("Usage: PlannerBaselineCheck (--generate|--verify) <fixture.txt>");
            System.exit(2);
        }
        String mode = args[0];
        Path fixture = Path.of(args[1]);

        String report = buildReport();
        if (mode.equals("--generate")) {
            if (fixture.getParent() != null) Files.createDirectories(fixture.getParent());
            Files.writeString(fixture, report, StandardCharsets.UTF_8);
            System.out.println("Generated planner baseline fixture: " + fixture);
            printSummary(report);
        } else {
            String expected = Files.readString(fixture, StandardCharsets.UTF_8).replace("\r\n", "\n");
            String actual = report.replace("\r\n", "\n");
            if (!expected.equals(actual)) {
                System.err.println("PLANNER BASELINE MISMATCH against " + fixture);
                String[] expLines = expected.split("\n", -1);
                String[] actLines = actual.split("\n", -1);
                int max = Math.max(expLines.length, actLines.length);
                int shown = 0;
                for (int i = 0; i < max && shown < 25; i++) {
                    String e = i < expLines.length ? expLines[i] : "<EOF>";
                    String a = i < actLines.length ? actLines[i] : "<EOF>";
                    if (!e.equals(a)) {
                        System.err.println("  line " + (i + 1) + ":");
                        System.err.println("    expected: " + e);
                        System.err.println("    actual  : " + a);
                        shown++;
                    }
                }
                System.exit(1);
            }
            System.out.println("PLANNER BASELINE VERIFIED OK (" + fixture + ")");
            printSummary(actual);
        }
    }

    private static void printSummary(String report) {
        for (String line : report.split("\n")) {
            if (line.startsWith("SUMMARY ") || line.startsWith("LIFECYCLE ") || line.startsWith("CHUNK_BORDER ") || line.startsWith("OVERALL_DIGEST ")) {
                System.out.println(line);
            }
        }
    }

    private static String buildReport() throws Exception {
        StringBuilder out = new StringBuilder();
        out.append("# Yggdrasil Basin Layer 1 (Pure Planner) Baseline Fixture\n");
        out.append("FORMAT=1\n");
        out.append("BIOMES=Preview.fakeBiomes\n");
        out.append("GRID_RADIUS=").append(RADIUS).append("\n");
        out.append("SEEDS=").append(Arrays.toString(SEEDS)).append("\n");

        MessageDigest overall = sha256();

        for (VillageSite.Rules rules : new VillageSite.Rules[]{VillageSite.Rules.LEGACY, VillageSite.Rules.TOWNS}) {
            out.append("\n[RULES ").append(rules.id()).append("]\n");
            int totalBasins = 0, towns = 0, noTowns = 0, docks = 0, townLandings = 0, abandoned = 0;
            int negCoords = 0, posCoords = 0;
            Map<String, Integer> sizes = new TreeMap<>();
            Map<String, Integer> treeForms = new TreeMap<>();
            Map<String, Integer> landingReasons = new TreeMap<>();

            for (long seed : SEEDS) {
                BasinLayout.useVillages(true);
                BasinLayout.useRules(rules);
                BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
                MessageDigest seedDigest = sha256();

                int sTowns = 0, sNoTowns = 0, sTownLandings = 0, sAbandoned = 0;
                Map<String, Integer> sSizes = new TreeMap<>();
                Map<String, Integer> sForms = new TreeMap<>();

                for (int gx = -RADIUS; gx <= RADIUS; gx++) {
                    for (int gz = -RADIUS; gz <= RADIUS; gz++) {
                        totalBasins++;
                        Basin basin = Basin.cell(seed, gx, gz);
                        if (basin.x() < 0 || basin.z() < 0) negCoords++; else posCoords++;
                        BasinLayout layout = basin.layout(seed);
                        TreeShape tree = layout.tree();
                        VillageSite v = layout.village();

                        sForms.merge(tree.form.name(), 1, Integer::sum);
                        treeForms.merge(tree.form.name(), 1, Integer::sum);

                        StringBuilder rec = new StringBuilder();
                        rec.append(String.format(Locale.ROOT,
                            "cell=%d,%d|basin=%d,%d|type=%s|center=%s|style=%s|open=%b|waterY=%d|tree=%.2f,%d,%.2f|form=%s|limbs=%d|crowns=%d|roots=%d|creeks=%d|falls=%d|ramps=%d|pools=%d|walkways=%d|extent=%.2f",
                            gx, gz, basin.x(), basin.z(), layout.type, layout.center, layout.style,
                            layout.openMeadow, layout.waterY, layout.treeX, layout.treeBaseY, layout.treeZ,
                            tree.form, tree.limbs.size(), tree.crowns.size(), tree.roots.size(),
                            layout.creeks.size(), layout.falls.size(), layout.ramps.size(), layout.pools.size(),
                            layout.walkways.size(), layout.extent));

                        // Deterministic terrain sample grid around trunk & chunk borders (sorted coordinates).
                        Terrain.Column col = new Terrain.Column();
                        int tx = (int) Math.floor(layout.treeX);
                        int tz = (int) Math.floor(layout.treeZ);
                        rec.append("|terrain=");
                        for (int dx = -64; dx <= 64; dx += 32) {
                            for (int dz = -64; dz <= 64; dz += 32) {
                                int x = tx + dx, z = tz + dz;
                                int top = Preview.fakeTop(seed, x, z, false);
                                Terrain.plan(layout, x, z, top, 63, col);
                                rec.append(col.kind.ordinal()).append(':').append(col.y).append(':')
                                    .append(col.water).append(':').append(col.deck).append(':')
                                    .append(col.path ? 1 : 0).append(',');
                            }
                        }

                        if (v != null) {
                            towns++;
                            sTowns++;
                            sSizes.merge(v.size.name(), 1, Integer::sum);
                            sizes.merge(v.size.name(), 1, Integer::sum);
                            if (v.dock != null) docks++;
                            OldLandingPlan.Result lr = v.landing(layout);
                            landingReasons.merge(lr.reason(), 1, Integer::sum);
                            if (lr.landing() != null) {
                                townLandings++;
                                sTownLandings++;
                            }
                            rec.append(String.format(Locale.ROOT,
                                "|town=%s@%d,%d,y=%d,relief=%d,link=%b,bays=%d,dock=%d,%d,%d,%d,%d",
                                v.size, v.chunkX, v.chunkZ, v.padY, v.relief, v.link != null, v.bays().size(),
                                v.dock.x(), v.dock.z(), v.dock.ax(), v.dock.az(), v.dock.length()));
                            rec.append("|landing=").append(canonicalLanding(lr));
                        } else {
                            noTowns++;
                            sNoTowns++;
                            OldLandingPlan.Result ab = layout.abandoned();
                            if (ab != null) {
                                abandoned++;
                                sAbandoned++;
                                rec.append("|abandoned=").append(canonicalLanding(ab));
                            } else {
                                rec.append("|abandoned=none");
                            }
                        }

                        String line = rec.toString();
                        update(seedDigest, line);
                        update(overall, rules.id() + "|" + seed + "|" + line);
                    }
                }
                String digest = hex(seedDigest.digest());
                out.append(String.format(Locale.ROOT,
                    "SEED rules=%s seed=%d basins=25 towns=%d no_towns=%d town_landings=%d abandoned=%d sizes=%s forms=%s digest=%s\n",
                    rules.id(), seed, sTowns, sNoTowns, sTownLandings, sAbandoned, sSizes, sForms, digest));
            }

            // Assertions: never report pass if key categories had 0 exercised cases.
            if (towns == 0 || noTowns == 0 || docks == 0) {
                throw new AssertionError("Missing town/no-town/dock coverage for " + rules.id());
            }
            if (treeForms.size() != TreeShape.Form.values().length) {
                throw new AssertionError("Missing tree forms for " + rules.id() + ": " + treeForms);
            }
            if (rules == VillageSite.Rules.TOWNS) {
                if (sizes.size() != VillageSite.Size.values().length) {
                    throw new AssertionError("Missing town sizes for 0.9.4: " + sizes);
                }
                if (townLandings == 0 || abandoned == 0) {
                    throw new AssertionError("Missing townLandings or abandoned landings for 0.9.4");
                }
            }
            if (negCoords == 0 || posCoords == 0) {
                throw new AssertionError("Missing positive/negative coordinate coverage");
            }

            out.append(String.format(Locale.ROOT,
                "SUMMARY rules=%s basins=%d towns=%d no_towns=%d docks=%d town_landings=%d abandoned=%d neg_coords=%d pos_coords=%d sizes=%s forms=%s landing_reasons=%s\n",
                rules.id(), totalBasins, towns, noTowns, docks, townLandings, abandoned, negCoords, posCoords,
                sizes, treeForms, landingReasons));
        }

        // Chunk-border & order-independence test (negative & positive chunk boundaries)
        String borderDigest = checkChunkBorders();
        out.append("CHUNK_BORDER status=OK digest=").append(borderDigest).append("\n");
        update(overall, "CHUNK_BORDER|" + borderDigest);

        // Generate Structures = false check + A -> B -> A world context lifecycle check
        String lifecycleDigest = checkWorldContextLifecycle();
        out.append("LIFECYCLE status=OK digest=").append(lifecycleDigest).append("\n");
        update(overall, "LIFECYCLE|" + lifecycleDigest);

        out.append("OVERALL_DIGEST ").append(hex(overall.digest())).append("\n");
        return out.toString();
    }

    private static String canonicalLanding(OldLandingPlan.Result r) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.reason());
        if (r.landing() != null) {
            var d = r.landing();
            sb.append(String.format(Locale.ROOT, "(%d,%d,%d,%d,%d)", d.x(), d.z(), d.ax(), d.az(), d.y()));
        }
        if (r.lectern() != null) {
            var b = r.lectern();
            sb.append(String.format(Locale.ROOT, "[lectern=%d,%d,%d,%d,%d]", b.x(), b.y(), b.z(), b.fx(), b.fz()));
        }
        sb.append("[signs=");
        for (var s : r.signs()) {
            var b = s.bank();
            sb.append(String.format(Locale.ROOT, "%d,%d,%d,%b,%s,%b;", b.x(), b.y(), b.z(), s.light(), s.turn(), s.later()));
        }
        // Sort water cells canonically by (x, z) before hashing/serializing.
        List<OldLandingPlan.Cell> cells = new ArrayList<>(r.water());
        cells.sort(Comparator.comparingInt(OldLandingPlan.Cell::x).thenComparingInt(OldLandingPlan.Cell::z));
        MessageDigest md = sha256();
        for (var c : cells) update(md, c.x() + "," + c.z());
        sb.append("][waterCount=").append(cells.size()).append(",waterHash=").append(hex(md.digest()).substring(0, 16)).append("]");
        return sb.toString();
    }

    private static String checkChunkBorders() {
        long seed = -5956141534498808409L;
        BasinLayout.useVillages(true);
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
        BasinLayout layout = Basin.cell(seed, -1, -1).layout(seed);

        int cx0 = Math.floorDiv((int) Math.floor(layout.treeX), 16) - 1;
        int cz0 = Math.floorDiv((int) Math.floor(layout.treeZ), 16) - 1;
        List<int[]> chunks = new ArrayList<>();
        for (int cx = cx0; cx <= cx0 + 2; cx++) {
            for (int cz = cz0; cz <= cz0 + 2; cz++) {
                chunks.add(new int[]{cx, cz});
            }
        }
        TreeMap<String, String> forward = sampleChunks(seed, layout, chunks);
        Collections.reverse(chunks);
        TreeMap<String, String> reverse = sampleChunks(seed, layout, chunks);
        if (!forward.equals(reverse)) {
            throw new AssertionError("Terrain plan differs across chunk iteration orders!");
        }
        MessageDigest md = sha256();
        forward.forEach((k, v) -> update(md, k + "=" + v));
        return hex(md.digest());
    }

    private static TreeMap<String, String> sampleChunks(long seed, BasinLayout layout, List<int[]> chunks) {
        TreeMap<String, String> map = new TreeMap<>();
        Terrain.Column c = new Terrain.Column();
        for (int[] ch : chunks) {
            int x0 = ch[0] * 16, z0 = ch[1] * 16;
            for (int i : new int[]{0, 15}) {
                for (int j : new int[]{0, 15}) {
                    int x = x0 + i, z = z0 + j;
                    Terrain.plan(layout, x, z, Preview.fakeTop(seed, x, z, false), 63, c);
                    map.put(String.format(Locale.ROOT, "%010d,%010d", x + 1_000_000_000, z + 1_000_000_000),
                        c.kind + ":" + c.y + ":" + c.water + ":" + c.deck + ":" + c.path);
                }
            }
        }
        return map;
    }

    /**
     * Simulates Yggdrasil.levelLoaded world switching: A -> B -> A.
     * World A: seed 12345, LEGACY (0.8.2), structures=true
     * World B: seed 42, TOWNS (0.9.4+), structures=false
     * World C (same seed as A, different rules/structures): seed 12345, TOWNS (0.9.4+), structures=true
     * Back to World A: verifies zero leakage of seed, rules, structures flag, or cached layouts.
     */
    private static String checkWorldContextLifecycle() {
        long seedA = 12345L, seedB = 42L;

        // Load A (1st time)
        String snapA1 = loadAndSnapshot(seedA, VillageSite.Rules.LEGACY, true);
        // Load B (different seed, rules=TOWNS, structures=false -> must have 0 villages and 0 abandoned)
        String snapB = loadAndSnapshot(seedB, VillageSite.Rules.TOWNS, false);
        if (!snapB.contains("towns=0,abandoned=0")) {
            throw new AssertionError("Generate Structures=false still produced town or abandoned landing: " + snapB);
        }
        // Load C (same seed as A, rules=TOWNS, structures=true)
        String snapC = loadAndSnapshot(seedA, VillageSite.Rules.TOWNS, true);
        if (snapC.equals(snapA1)) {
            throw new AssertionError("LEGACY and TOWNS produced identical snapshots for seed " + seedA);
        }
        // Reload A (2nd time) -> must match snapA1 byte-for-byte
        String snapA2 = loadAndSnapshot(seedA, VillageSite.Rules.LEGACY, true);
        if (!snapA1.equals(snapA2)) {
            throw new AssertionError("A -> B -> C -> A leaked world context!\n  A1=" + snapA1 + "\n  A2=" + snapA2);
        }
        // Reload C (2nd time) -> must match snapC byte-for-byte
        String snapC2 = loadAndSnapshot(seedA, VillageSite.Rules.TOWNS, true);
        if (!snapC.equals(snapC2)) {
            throw new AssertionError("A -> C -> A -> C leaked world context!\n  C1=" + snapC + "\n  C2=" + snapC2);
        }
        MessageDigest md = sha256();
        update(md, snapA1);
        update(md, snapB);
        update(md, snapC);
        return hex(md.digest());
    }

    private static String loadAndSnapshot(long seed, VillageSite.Rules rules, boolean generateStructures) {
        // Matches Yggdrasil.levelLoaded order: useRules -> useVillages -> useBiomes (which clears CACHE).
        BasinLayout.useRules(rules);
        BasinLayout.useVillages(generateStructures);
        BasinLayout.useBiomes(seed, Preview.fakeBiomes(seed));
        int towns = 0, abandoned = 0;
        StringBuilder sb = new StringBuilder();
        for (int gx = -1; gx <= 1; gx++) {
            for (int gz = -1; gz <= 1; gz++) {
                BasinLayout l = Basin.cell(seed, gx, gz).layout(seed);
                VillageSite v = l.village();
                OldLandingPlan.Result ab = l.abandoned();
                if (v != null) towns++;
                if (ab != null) abandoned++;
                sb.append(gx).append(',').append(gz).append('=')
                    .append(v == null ? "none" : v.size + "@" + v.chunkX + "," + v.chunkZ)
                    .append('/').append(ab == null ? "noab" : ab.landing().x() + "," + ab.landing().z())
                    .append(';');
            }
        }
        return "rules=" + BasinLayout.rules().id() + ",towns=" + towns + ",abandoned=" + abandoned + "|" + sb;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void update(MessageDigest md, String s) {
        md.update(s.getBytes(StandardCharsets.UTF_8));
        md.update((byte) '\n');
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
        return sb.toString();
    }
}
