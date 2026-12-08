package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Necessary endpoint tests before attempting route connectivity. Run on allowed, assembled towns only. */
final class LandingSurvey {
    private static boolean drewExample;
    static void measure(long seed, int gx, int gz, BasinLayout layout, VillageSite site, net.minecraft.core.RegistryAccess access) {
        var creek = layout.creeks.get(site.portCreek);
        double nearest = Double.POSITIVE_INFINITY;
        TreeShape.Root closest = null;
        long start = System.nanoTime();
        var result = site.landing(layout);
        long micros = (System.nanoTime()-start)/1000;
        for (var root : layout.tree().roots) {
            double gap = creek.distance(root.archX(), root.archZ(), null);
            if (closest == null || gap < nearest) {
                nearest = gap;
                closest = root;
            }
        }
        if (result.lectern()==null) throw new AssertionError("Missing dry lectern site in " + gx + "," + gz);
        checkBook(result,access);
        System.out.printf("JOURNAL %d,%d,%d,%d,%d,%s,%s%n",seed,gx,gz,result.lectern().x(),result.lectern().z(),
            result.landing()==null?"cargo":"guide",result.signs().stream().map(s -> s.light()?"LAMP":s.turn().name()).toList());
        if (result.landing() != null) checkBlocks(result.landing());
        if (!drewExample && result.landing() != null) {
            drawExample(seed, gx, gz, layout, site, closest);
            drewExample = true;
        }
        String outcome = result.reason();
        System.out.printf(Locale.ROOT, "LANDING %d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%s%n",
            seed, gx, gz, site.portCreek, site.portSegment, site.dock.x(), site.dock.z(),
            Math.round(closest.archX()), Math.round(closest.archZ()), Math.round(layout.treeX), Math.round(layout.treeZ), micros, outcome);
    }

    /** Local X/Z diagram: the actual port creek, town pier, selected arch and trunk at equal scale. */
    private static void drawExample(long seed, int gx, int gz, BasinLayout layout, VillageSite site, TreeShape.Root root) {
        var creek = layout.creeks.get(site.portCreek);
        int x0 = (int)Math.min(site.dock.x(), Math.min(root.archX(), layout.treeX)) - 36;
        int z0 = (int)Math.min(site.dock.z(), Math.min(root.archZ(), layout.treeZ)) - 36;
        int width = (int)Math.max(site.dock.x(), Math.max(root.archX(), layout.treeX)) - x0 + 80;
        int height = (int)Math.max(site.dock.z(), Math.max(root.archZ(), layout.treeZ)) - z0 + 50;
        var path = java.nio.file.Path.of("build/offline-review/landing-" + seed + ".svg");
        try (var out = new java.io.PrintWriter(java.nio.file.Files.newBufferedWriter(path))) {
            out.printf("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 %d %d'><title>Rootbank %d (%d,%d)</title>", width,height,seed,gx,gz);
            out.println("<rect width='100%' height='100%' fill='#edf1e5'/><polyline fill='none' stroke='#3484aa' stroke-width='4' points='");
            for (int i = 0; i < creek.n; i++) out.printf("%d,%d ", Math.round(creek.x[i])-x0, Math.round(creek.z[i])-z0);
            out.println("'/>");
            var landing = site.landing(layout).landing();
            marker(out, landing.x()-x0, landing.z()-z0, "Landing", "#962d26");
            marker(out, site.dock.x()-x0, site.dock.z()-z0, "Dock", "#82401a");
            marker(out, (int)root.archX()-x0, (int)root.archZ()-z0, "Root arch", "#703493");
            marker(out, (int)layout.treeX-x0, (int)layout.treeZ-z0, "Tree", "#205e37");
            out.println("</svg>");
            if (out.checkError()) throw new java.io.IOException("Could not write " + path);
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    private static void checkBook(OldLandingPlan.Result result,net.minecraft.core.RegistryAccess access) {
        if(OldLandingPlan.bearing(0,-10,10,0)!=OldLandingPlan.Turn.RIGHT ||
            OldLandingPlan.bearing(0,10,10,0)!=OldLandingPlan.Turn.LEFT ||
            OldLandingPlan.bearing(10,0,-10,0)!=OldLandingPlan.Turn.BACK ||
            OldLandingPlan.bearing(10,0,10,0)!=OldLandingPlan.Turn.LANDMARK) throw new AssertionError("Boat heading");
        for(boolean guide:new boolean[]{false,true}) {
            if(guide && result.landing()==null) continue;
            var stack=RiverJournal.book(result,guide);
            var pos=BlockPos.ZERO;
            var state=Blocks.LECTERN.defaultBlockState();
            var stand=new net.minecraft.world.level.block.entity.LecternBlockEntity(pos,state);
            stand.setBook(stack);
            var saved=stand.saveWithoutMetadata(access);
            var restored=new net.minecraft.world.level.block.entity.LecternBlockEntity(pos,state);
            restored.loadWithComponents(saved,access);
            if(!net.minecraft.world.item.ItemStack.matches(stack,restored.getBook()))
                throw new AssertionError("Book changed during lectern reload");
            restored.setBook(net.minecraft.world.item.ItemStack.EMPTY);
            var empty=new net.minecraft.world.level.block.entity.LecternBlockEntity(pos,state);
            empty.loadWithComponents(restored.saveWithoutMetadata(access),access);
            if(!empty.getBook().isEmpty()) throw new AssertionError("Removed book returned");
            var content=stack.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT);
            if(content==null || content.pages().size()!=1) throw new AssertionError("Expected one page");
        }
    }

    private static void checkBlocks(OldLandingPlan.Landing site) {
        List<ChunkPos> chunks = new ArrayList<>();
        for (int x=(site.x()-10)>>4; x<=(site.x()+10)>>4; x++)
            for (int z=(site.z()-10)>>4; z<=(site.z()+10)>>4; z++) chunks.add(new ChunkPos(x,z));
        Map<BlockPos,Block> forward = new HashMap<>(), reverse = new HashMap<>();
        var room = new BoundingBox(site.x(),site.y(),site.z(),site.x(),site.y(),site.z());
        for (ChunkPos chunk : chunks) {
            OldLanding.blocks(chunk,List.of(),site,(p,b) -> {
                if (!new ChunkPos(p).equals(chunk) || forward.put(p,b)!=null)
                    throw new AssertionError("Duplicated or cross-chunk cell " + p);
            });
            OldLanding.blocks(chunk,List.of(room),site,(p,b) -> { throw new AssertionError("Portal overlap"); });
        }
        Collections.reverse(chunks);
        for (ChunkPos chunk : chunks) OldLanding.blocks(chunk,List.of(),site,reverse::put);
        if (!forward.equals(reverse) || Collections.frequency(forward.values(),Blocks.CHEST)!=1)
            throw new AssertionError("Landing blocks differ or chest count incorrect");
    }

    private static void marker(java.io.PrintWriter out, int x, int z, String name, String color) {
        out.printf("<circle cx='%d' cy='%d' r='5' fill='%s'/><text x='%d' y='%d' font-family='sans-serif' font-size='13'>%s</text>%n",
            x,z,color,x+7,z-6,name);
    }

}
