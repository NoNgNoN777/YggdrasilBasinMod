package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Immutable after construction. Each decoration call owns just its local slice. */
final class CanopyWalk {
    private record Column(int x, int z) {
        Column move(Direction d, int n) { return new Column(x+d.getStepX()*n,z+d.getStepZ()*n); }
    }
    private record Tile(int y, Direction ascent) {}
    final Map<Long, List<Map.Entry<BlockPos,BlockState>>> chunks = new HashMap<>();
    private static final Map<TreeShape,CanopyWalk> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    static void draw(BasinLayout layout, ChunkAccess chunk, List<BoundingBox> rooms) {
        int cx = chunk.getPos().getMinBlockX(), cz = chunk.getPos().getMinBlockZ();
        if (Math.abs(cx-layout.treeX)>110 || Math.abs(cz-layout.treeZ)>110) return;
        TreeShape tree = layout.tree();
        CanopyWalk plan;
        synchronized (tree) {
            plan = CACHE.get(tree);
            if (plan == null) { plan = new CanopyWalk(layout,tree); CACHE.put(tree,plan); }
        }
        var blocks = plan.chunks.get(chunk.getPos().toLong());
        if (blocks == null) return;
        for (var block : blocks) {
            BlockPos p = block.getKey();
            if (!chunk.isOutsideBuildHeight(p) && rooms.stream().noneMatch(b -> b.isInside(p)))
                chunk.setBlockState(p,block.getValue(),false);
        }
    }

    CanopyWalk(BasinLayout layout, TreeShape tree) {
        // A branch segment ending at a fork has at least two outgoing segments.
        for (var limb : tree.limbs) {
            if (limb.part()!=TreeShape.Part.BRANCH) continue;
            double x=limb.ax()+limb.vx(), y=limb.ay()+limb.vy(), z=limb.az()+limb.vz();
            if (y>tree.baseY+(TreeShape.TOP_Y-tree.baseY)*.72) continue;
            long arms=tree.limbs.stream().filter(b -> Math.abs(b.ax()-x)+Math.abs(b.ay()-y)+Math.abs(b.az()-z)<.01).count();
            if (arms<2) continue;
            Column fork=new Column((int)Math.floor(x),(int)Math.floor(z));
            int deck=(int)Math.ceil(y+limb.rb());
            for (int radius : new int[]{64,72,80,88,96}) for (boolean clockwise : new boolean[]{true,false}) {
                if (tryRoute(layout,tree,fork,deck,radius,clockwise)) return;
            }
        }
    }

    private boolean tryRoute(BasinLayout layout, TreeShape tree, Column fork, int deck, int radius, boolean clockwise) {
        int cx=(int)Math.floor(layout.treeX), cz=(int)Math.floor(layout.treeZ);
        int dx=fork.x-cx, dz=fork.z-cz;
        Direction out=Math.abs(dx)>Math.abs(dz) ? (dx>0?Direction.EAST:Direction.WEST) : (dz>0?Direction.SOUTH:Direction.NORTH);
        int bridge=radius-Math.max(Math.abs(dx),Math.abs(dz));
        if (bridge<3 || deck+3>319) return false;
        Map<Column,Tile> path=new LinkedHashMap<>();
        for (int a=-2;a<=2;a++) for(int b=-2;b<=2;b++) path.put(new Column(fork.x+a,fork.z+b),new Tile(deck,null));
        Column p=fork.move(out,bridge);
        for(int i=2;i<=bridge;i++) for(int w=0;w<2;w++) path.put(fork.move(out,i).move(out.getClockWise(),w),new Tile(deck,null));
        int anchor=deck-1;
        for (Column c:path.keySet()) {
            for (var l:tree.limbs) {
                if(c.x<l.minX() || c.x>l.maxX() || c.z<l.minZ() || c.z>l.maxZ()) continue;
                for(int h=deck-1;h<=Math.min(l.maxY(),deck+30);h++) {
                    if(inWood(l,c,h)) anchor=Math.max(anchor,h);
                }
            }
        }
        int bridgeY=anchor+1;
        if(bridgeY>deck+24) return false;
        path.replaceAll((col,tile)->new Tile(bridgeY,null));
        Direction travel=clockwise?out.getClockWise():out.getCounterClockWise();
        int y=bridgeY;
        Column entrance=null;
        for (int i=0;i<radius*7;i++) {
            Column next=p.move(travel,1);
            boolean corner=Math.max(Math.abs(next.x-cx),Math.abs(next.z-cz))>radius;
            if(corner) {
                // Fill the inner corner of the two-wide landing.
                path.put(p.move(out.getOpposite(),1),new Tile(y,null));
                out=travel;
                travel=clockwise?out.getClockWise():out.getCounterClockWise();
                next=p.move(travel,1);
            }
            boolean drop=!corner && i%2==1 && i%24>3;
            if(drop) y--;
            Tile tile=new Tile(drop ? y+1 : y,drop?travel.getOpposite():null);
            path.put(next,tile);
            path.put(next.move(out.getOpposite(),1),tile);
            p=next;
            if(y<=tree.baseY+12 && !drop) {
                Terrain.Column ground=new Terrain.Column();
                Terrain.plan(layout,p.x,p.z,64,63,ground);
                if(ground.kind==Terrain.Kind.FLOOR && ground.water==Terrain.NONE && ground.y==y) { entrance=p; break; }
                if(y<ground.y-1) return false;
            }
        }
        if(entrance==null || layout.waterEdge(entrance.x,entrance.z,null)<3) return false;
        for(var e:path.entrySet()) {
            Column c=e.getKey(); int h=e.getValue().y;
            for(var l:tree.limbs) {
                if(c.x<l.minX() || c.x>l.maxX() || c.z<l.minZ() || c.z>l.maxZ() || h>l.maxY() || h+3<l.minY()) continue;
                for(int k=1;k<=3;k++) if(inWood(l,c,h+k)) return false;
            }
        }
        for(var e:path.entrySet()) {
            Column c=e.getKey(); Tile t=e.getValue();
            put(c,t.y,t.ascent==null?Blocks.DARK_OAK_PLANKS.defaultBlockState():Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,t.ascent));
            for(int k=1;k<=3;k++) put(c,t.y+k,Blocks.AIR.defaultBlockState());
            for(Direction d:Direction.Plane.HORIZONTAL) {
                Column edge=c.move(d,1);
                if(path.containsKey(edge) || Math.abs(edge.x-entrance.x)+Math.abs(edge.z-entrance.z)<=4) continue;
                put(edge,t.y,Blocks.DARK_OAK_PLANKS.defaultBlockState());
                put(edge,t.y+1,Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            }
        }
        for(int a : new int[]{-2,2}) for(int b : new int[]{-2,2}) {
            Column foot=new Column(fork.x+a,fork.z+b);
            for(int h=bridgeY-1;h>=deck-16;h--) {
                boolean wood=false;
                for(var limb:tree.limbs) if(inWood(limb,foot,h)) { wood=true; break; }
                if(wood) break;
                put(foot,h,Blocks.DARK_OAK_LOG.defaultBlockState());
            }
        }
        return true;
    }

    private static boolean inWood(TreeShape.Limb l,Column c,int y) {
        double x=c.x+.5-l.ax(), dy=y+.5-l.ay(), z=c.z+.5-l.az();
        double t=Math.clamp((x*l.vx()+dy*l.vy()+z*l.vz())/Math.max(1e-9,l.len2()),0,1);
        x-=t*l.vx(); dy-=t*l.vy(); z-=t*l.vz();
        double r=l.ra()+t*(l.rb()-l.ra());
        return x*x+dy*dy+z*z<=r*r;
    }
    private void put(Column c,int y,BlockState state) {
        long key=net.minecraft.world.level.ChunkPos.asLong(c.x>>4,c.z>>4);
        chunks.computeIfAbsent(key,k -> new ArrayList<>()).add(Map.entry(new BlockPos(c.x,y,c.z),state));
    }
}
