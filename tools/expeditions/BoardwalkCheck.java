package forest.yggdrasil;

/** Regression for alternating lake/creek deck columns, including the chunk border at X=10128. */
public final class BoardwalkCheck {
    public static void main(String[] args) {
        long seed = 12345;
        Preview.FAKE = Preview.fakeBiomes(seed);
        BasinLayout.useBiomes(seed, Preview.FAKE);
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout layout = BasinLayout.of(seed, Basin.cell(seed, 0, 1));
        int[][] points = {{10129,20788},{10129,20789},{10128,20789},{10128,20790},{10127,20790}};
        int last = Terrain.NONE;
        for (int[] p : points) {
            Terrain.Column c = new Terrain.Column();
            Terrain.plan(layout,p[0],p[1],Preview.fakeTop(seed,p[0],p[1],false),63,c);
            if(c.deck == Terrain.NONE) throw new AssertionError("Missing deck at " + p[0] + "," + p[1]);
            if(last != Terrain.NONE && Math.abs(last-c.deck)>1) throw new AssertionError("High deck step");
            last=c.deck;
        }
        System.out.println("Boardwalk continuity checks passed");
    }
}
