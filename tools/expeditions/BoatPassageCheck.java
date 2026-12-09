package forest.yggdrasil;

import java.util.Map;
import java.util.TreeMap;

/**
 * Boats must still reach old landings. A deck one or two blocks above the water closes a channel to boats
 * (OldLandingPlan treats it as blocked), so a walkway must never lay one over a flowing creek. 0.9.4 once did
 * (f01c8cc) to join harbour decks to creek crossings, and town landings fell from about 58% to 32% of towns.
 *
 * Checks, on the simulated biomes the preview uses:
 *  1. the creek columns where that walkway crosses near X=10128 (seed 12345) are waded, not decked;
 *  2. under the 0.9.4 rules at least MIN_TOWN_SHARE of towns get an old landing;
 *  3. under the 0.8.2 rules the landing count is exactly LEGACY_LANDINGS, as before 0.9.4.
 *
 * Run from the repository root after compiling the pure planning classes with Preview:
 * java -cp classes forest.yggdrasil.BoatPassageCheck
 */
public final class BoatPassageCheck {
    static final long[] SEEDS = {12345, 42, 9876};
    static final int RADIUS = 3;
    /** Measured 0.551 (54 of 98 towns) when this check was written; f01c8cc gave 0.276 (27 of 98). */
    static final double MIN_TOWN_SHARE = 0.50;
    static final int LEGACY_LANDINGS = 8;

    public static void main(String[] args) {
        creekStaysOpen();
        int legacy = landings(VillageSite.Rules.LEGACY)[0];
        int[] towns = landings(VillageSite.Rules.TOWNS);
        double share = (double) towns[0] / towns[1];
        System.out.printf("old landings: 0.8.2 rules %d, 0.9.4 rules %d of %d towns (%.1f%%)%n", legacy, towns[0], towns[1], 100 * share);
        if (legacy != LEGACY_LANDINGS) throw new AssertionError("0.8.2 rules changed: " + legacy + " old landings, expected " + LEGACY_LANDINGS);
        if (share < MIN_TOWN_SHARE) throw new AssertionError(String.format("0.9.4 old landings fell to %.1f%% of towns (minimum %.0f%%)", 100 * share, 100 * MIN_TOWN_SHARE));
        System.out.println("Boat passage checks passed");
    }

    /** The walkway near X=10128 crosses a creek beside the town harbour: the creek columns must not carry a low deck. */
    static void creekStaysOpen() {
        long seed = 12345;
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout layout = BasinLayout.of(seed, Basin.cell(seed, 0, 1));
        int[][] creek = {{10129, 20787}, {10129, 20788}, {10128, 20789}, {10127, 20790}};
        for (int[] p : creek) {
            Terrain.Column c = new Terrain.Column();
            Terrain.plan(layout, p[0], p[1], Preview.fakeTop(seed, p[0], p[1], false), 63, c);
            if (c.water != layout.waterY) throw new AssertionError("Expected creek water at " + p[0] + "," + p[1]);
            if (c.deck != Terrain.NONE && c.deck <= layout.waterY + 2)
                throw new AssertionError("Low deck over the creek at " + p[0] + "," + p[1] + " blocks boats (deck Y " + c.deck + ")");
        }
    }

    /** {old landings, towns} over SEEDS within RADIUS regions, for one rule set. */
    static int[] landings(VillageSite.Rules rules) {
        BasinLayout.useRules(rules);
        Map<String, Integer> why = new TreeMap<>();
        int towns = 0;
        for (long seed : SEEDS) {
            Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
            for (int gx = -RADIUS; gx <= RADIUS; gx++) for (int gz = -RADIUS; gz <= RADIUS; gz++) {
                BasinLayout layout = BasinLayout.of(seed, Basin.cell(seed, gx, gz));
                VillageSite v = layout.village();
                if (v == null) continue;
                towns++;
                why.merge(v.landing(layout).reason(), 1, Integer::sum);
            }
        }
        System.out.println(rules.id() + " " + why);
        return new int[] {why.getOrDefault("landing", 0), towns};
    }
}
