package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;

/** Check final per-chunk writes, including clearances, chunk ownership and floor connectivity. */
public class CanopySurvey {
    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Set<String> covered=new TreeSet<>();
        int count=0;
        for(long seed:new long[]{12345,42,9876,2715643205197661502L}) {
            BasinLayout.useBiomes(seed,Preview.fakeBiomes(seed));
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                BasinLayout l=Basin.cell(seed,x,z).layout(seed);
                CanopyWalk walk=new CanopyWalk(l,l.tree());
                Map<BlockPos,BlockState> blocks=new HashMap<>();
                walk.chunks.forEach((key,writes)->writes.forEach(e->{
                    BlockPos p=e.getKey();
                    if(new ChunkPos(p).toLong()!=key || p.getY()>319) throw new AssertionError(p);
                    blocks.put(p,e.getValue());
                }));
                if(blocks.isEmpty()) continue;
                Set<BlockPos> floors=new HashSet<>();
                blocks.forEach((p,b)->{
                    if ((b.is(Blocks.DARK_OAK_PLANKS)||b.is(Blocks.DARK_OAK_STAIRS))
                        && blocks.get(p.above())!=null && blocks.get(p.above()).isAir()
                        && blocks.get(p.above(2))!=null && blocks.get(p.above(2)).isAir()) floors.add(p);
                });
                var queue=new ArrayDeque<BlockPos>();
                var start=Collections.min(floors,Comparator.comparingInt(BlockPos::getY));
                queue.add(start); floors.remove(start);
                while(!queue.isEmpty()) {
                    var p=queue.remove();
                    for(var d:Direction.Plane.HORIZONTAL) for(int dy=-1;dy<=1;dy++) {
                        var q=p.relative(d).above(dy);
                        if(floors.remove(q)) queue.add(q);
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
            }
        }
        System.out.println("Walks "+count+"/100; coverage "+covered);
        if(covered.size()!=6) throw new AssertionError("Missing coverage");
    }
}
