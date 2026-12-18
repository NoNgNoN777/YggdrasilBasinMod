package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;

/**
 * Check final per-chunk writes, including clearances, chunk ownership and floor connectivity.
 * With the argument "wide" it runs 24 further seeds (600 basins), reports every failure and does not require coverage.
 */
public class CanopySurvey {
    // Top heights in half blocks at the exit/entry face of a straight stair.
    private static int edge(BlockPos p, BlockState state, Direction face) {
        int top=2*p.getY()+2;
        return (state.is(Blocks.DARK_OAK_STAIRS) || state.getBlock() instanceof StairBlock)
            && state.getValue(StairBlock.FACING)==face.getOpposite()
            ? top-1 : top;
    }
    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        boolean wide=args.length>0 && args[0].equals("wide");
        BasinLayout.useRules(VillageSite.Rules.fromProperty());
        long[] seeds=wide ? new java.util.Random(77).longs(24).toArray() : new long[]{12345,42,9876,2715643205197661502L,-5956141534498808409L};
        strongholdReach();
        Set<String> covered=new TreeSet<>();
        int count=0, basins=0, failures=0, widest=0;
        List<Long> planningTimes=new ArrayList<>();
        for(long seed:seeds) {
            BasinLayout.useBiomes(seed,Preview.fakeBiomes(seed));
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                basins++;
                try {
                BasinLayout l=Basin.cell(seed,x,z).layout(seed);
                l.village();
                var tree=l.tree();
                long started=System.nanoTime();
                CanopyWalk walk=new CanopyWalk(l,tree);
                planningTimes.add((System.nanoTime()-started)/1_000_000);
                if(seed==12345 && x==-1 && z==2) {
                    // Westmost rail at the largest candidate radius, including the full owning chunk.
                    var west= new ChunkPos(BlockPos.containing(Math.floor(l.treeX)-97,0,l.treeZ));
                    if(!CanopyWalk.nearTree(l,west)) throw new AssertionError("West edge clipped");
                }
                Map<BlockPos,BlockState> blocks=new HashMap<>();
                walk.chunks.forEach((key,writes)->writes.forEach(e->{
                    BlockPos p=e.getKey();
                    if(!CanopyWalk.nearTree(l,new ChunkPos(key))) throw new AssertionError("Skipped chunk "+p);
                    if(new ChunkPos(p).toLong()!=key || p.getY()>319) throw new AssertionError(p);
                    blocks.put(p,e.getValue());
                }));
                if(blocks.isEmpty()) continue;
                if(blocks.values().stream().noneMatch(b -> b.is(Blocks.LANTERN))) throw new AssertionError("Missing lights");
                for(var e:blocks.entrySet()) {
                    var p=e.getKey();
                    if(Math.hypot(p.getX()+.5-l.treeX,p.getZ()+.5-l.treeZ)>83) throw new AssertionError("Oversized walk");
                    for(var limb:tree.limbs) if(limb.contains(p.getX(),p.getY(),p.getZ())) throw new AssertionError("Cut wood "+p);
                }
                int treeChunkX=((int)Math.floor(l.treeX))>>4, treeChunkZ=((int)Math.floor(l.treeZ))>>4;
                for(var p:blocks.keySet())
                    widest=Math.max(widest,Math.max(Math.abs((p.getX()>>4)-treeChunkX),Math.abs((p.getZ()>>4)-treeChunkZ)));
                Set<BlockPos> floors=new HashSet<>();
                blocks.forEach((p,b)->{
                    if ((b.is(Blocks.DARK_OAK_PLANKS) || b.is(net.minecraft.tags.BlockTags.PLANKS) || b.getBlock() instanceof StairBlock)
                        && blocks.get(p.above())!=null && blocks.get(p.above()).isAir()
                        && blocks.get(p.above(2))!=null && blocks.get(p.above(2)).isAir()) floors.add(p);
                });
                var queue=new ArrayDeque<BlockPos>();
                var start=walk.entryFloor;
                if(!floors.contains(start) || !floors.contains(walk.lookoutFloor)) throw new AssertionError("Missing route endpoint");
                // One walk level per column: a lower lap must never run under an upper one within head height.
                Map<Long,List<Integer>> levels=new HashMap<>();
                for(var f:floors) levels.computeIfAbsent(ChunkPos.asLong(f.getX(),f.getZ()),k -> new ArrayList<>()).add(f.getY());
                for(var ys:levels.values()) {
                    Collections.sort(ys);
                    for(int i=1;i<ys.size();i++) if(ys.get(i)-ys.get(i-1)<=3) throw new AssertionError("Stacked floors "+ys);
                }
                Terrain.Column ground=new Terrain.Column();
                Terrain.plan(l,start.getX(),start.getZ(),64,63,ground);
                if(ground.water!=Terrain.NONE || start.getY()!=ground.y) throw new AssertionError("Entry above ground");
                queue.add(start); floors.remove(start);
                while(!queue.isEmpty()) {
                    var p=queue.remove();
                    for(var d:Direction.Plane.HORIZONTAL) for(int dy=-1;dy<=1;dy++) {
                        var q=p.relative(d).above(dy);
                        if(floors.contains(q) && Math.abs(edge(p,blocks.get(p),d)-edge(q,blocks.get(q),d.getOpposite()))<=1) {
                            floors.remove(q); queue.add(q);
                        }
                    }
                }
                if(!floors.isEmpty()) throw new AssertionError("Disconnected "+seed+"/"+x+"/"+z);
                if (covered.add(l.tree().form+"/"+(l.village()!=null))) {
                    var rebuilt=new CanopyWalk(l,new TreeShape(l));
                    Map<BlockPos,BlockState> reverse=new HashMap<>();
                    var keys=new ArrayList<>(rebuilt.chunks.keySet());
                    Collections.reverse(keys);
                    for(long key:keys) for(var e:rebuilt.chunks.get(key)) reverse.put(e.getKey(),e.getValue());
                    if(!reverse.equals(blocks)) throw new AssertionError("Chunk replay differs");
                }
                count++;
                } catch(AssertionError e) {
                    if(!wide) throw e;
                    failures++;
                    System.out.println("FAIL seed "+seed+" cell "+x+","+z+": "+e.getMessage());
                }
            }
        }
        System.out.println("Walks "+count+"/"+basins+" with town rules "+BasinLayout.rules().id()+"; coverage "+covered);
        System.out.println("Widest write "+widest+" chunks from the trunk chunk (stronghold rule allows "
            +(CanopyWalk.STRONGHOLD_CHUNKS-RiverJournal.LANDING_CHUNKS)+")");
        if(widest>CanopyWalk.STRONGHOLD_CHUNKS-RiverJournal.LANDING_CHUNKS) throw new AssertionError("Walk wider than the stronghold margin");
        Collections.sort(planningTimes);
        System.out.printf("New plan with tree and village prepared: median %d ms, p95 %d ms, max %d ms%n",
            planningTimes.get(planningTimes.size()/2),planningTimes.get(planningTimes.size()*95/100-1),planningTimes.get(planningTimes.size()-1));
        if(wide) {
            System.out.println("Wide failures "+failures);
            if(count==0) throw new AssertionError("No walks generated");
            if(failures>0) throw new AssertionError(failures+" basins failed");
        } else if(covered.size()!=6) throw new AssertionError("Missing coverage");
    }

    /** A stronghold start at the margin drops the walk; one chunk further out keeps it. */
    private static void strongholdReach() {
        int x=-1000, z=2000, n=CanopyWalk.STRONGHOLD_CHUNKS;
        for(int[] d:new int[][]{{1,0},{-1,0},{0,1},{0,-1},{1,1}}) {
            var edge=new ChunkPos((x>>4)+d[0]*n,(z>>4)+d[1]*n);
            var beyond=new ChunkPos((x>>4)+d[0]*(n+1),(z>>4)+d[1]*(n+1));
            if(RiverJournal.clearOfStarts(List.of(edge),x,z,n) || !RiverJournal.clearOfStarts(List.of(beyond),x,z,n)
                || !RiverJournal.clearOfStarts(List.of(),x,z,n)) throw new AssertionError("Stronghold margin");
        }
    }
}
