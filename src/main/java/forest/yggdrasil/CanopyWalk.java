package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.server.level.ServerLevel;

/** Immutable after construction. Each decoration call owns just its local slice. */
final class CanopyWalk {
    private record Column(int x, int z) {
        Column move(Direction d, int n) { return new Column(x+d.getStepX()*n,z+d.getStepZ()*n); }
    }
    private record Tile(int y, Direction ascent) {}
    private record Lookout(Column fork, int height, double obstruction) {}
    private record Variant(boolean modern, boolean rooted, TreeWood wood) {}
    private final boolean rooted;
    private final TreeWood wood;
    BlockPos entryFloor, lookoutFloor, lookoutCenter;
    static boolean nearTree(BasinLayout layout, net.minecraft.world.level.ChunkPos chunk) {
        return chunk.getMaxBlockX() >= layout.treeX-110 && chunk.getMinBlockX() <= layout.treeX+110
            && chunk.getMaxBlockZ() >= layout.treeZ-110 && chunk.getMinBlockZ() <= layout.treeZ+110;
    }
    final Map<Long, List<Map.Entry<BlockPos,BlockState>>> chunks = new HashMap<>();
    private static final Map<TreeShape, Map<Variant, CanopyWalk>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    static void clearCache() {
        CACHE.clear();
    }

    static int cacheSize() {
        return CACHE.size();
    }

    static CanopyWalk getOrCreate(BasinLayout layout, TreeShape tree, boolean modern, boolean rooted) {
        return getOrCreate(layout, tree, modern, rooted, TreeWood.DARK_OAK);
    }

    static CanopyWalk getOrCreate(BasinLayout layout, TreeShape tree, boolean modern, boolean rooted, TreeWood wood) {
        Variant key = new Variant(modern, rooted, wood);
        synchronized (tree) {
            Map<Variant, CanopyWalk> byVariant = CACHE.computeIfAbsent(tree, k -> new HashMap<>());
            CanopyWalk plan = byVariant.get(key);
            if (plan == null) {
                plan = new CanopyWalk(layout, tree, modern, rooted, wood);
                byVariant.put(key, plan);
            }
            return plan;
        }
    }
    /**
     * Stronghold starts this many chunks from the trunk on either axis drop the whole walk. The widest walk reaches
     * 97 blocks from the trunk (radius 96 plus its rail), about 7 chunks beyond the 12 kept clear of an old landing.
     * The answer depends on the trunk alone, so every chunk of the basin makes the same choice; skipping single
     * blocks inside a portal room instead left holes, and neighbouring chunks did not always see the same rooms.
     */
    static final int STRONGHOLD_CHUNKS = RiverJournal.LANDING_CHUNKS + 7;

    static void draw(ServerLevel level, BasinLayout layout, ChunkAccess chunk) {
        draw(level, layout, chunk, TreeWood.forLevel(level));
    }

    static void draw(ServerLevel level, BasinLayout layout, ChunkAccess chunk, TreeWood wood) {
        draw(level, layout, chunk, wood, null);
    }

    static void draw(ServerLevel level, BasinLayout layout, ChunkAccess chunk, TreeWood wood, HeartwoodPlan heartwood) {
        if (!nearTree(layout,chunk.getPos())) return;
        if (!RiverJournal.clearOfStrongholds(level,(int)Math.floor(layout.treeX),(int)Math.floor(layout.treeZ),STRONGHOLD_CHUNKS)) return;
        CanopyWalk plan = getOrCreate(layout, layout.tree(), ExpeditionWorldOrigin.spiral(level), ExpeditionWorldOrigin.rooted(level), wood);
        var blocks = plan.chunks.get(chunk.getPos().toLong());
        if (blocks == null) return;
        for (var block : blocks) {
            BlockPos p = block.getKey();
            if (heartwood != null && heartwood.isCanopyOpening(p.getX(), p.getY(), p.getZ())) continue;
            if (!chunk.isOutsideBuildHeight(p)) chunk.setBlockState(p,block.getValue(),false);
        }
    }

    CanopyWalk(BasinLayout layout, TreeShape tree) {
        this(layout, tree, true, true, TreeWood.DARK_OAK);
    }

    CanopyWalk(BasinLayout layout, TreeShape tree, TreeWood wood) {
        this(layout, tree, true, true, wood);
    }

    private CanopyWalk(BasinLayout layout, TreeShape tree, boolean modern, boolean rooted) {
        this(layout, tree, modern, rooted, TreeWood.DARK_OAK);
    }

    private CanopyWalk(BasinLayout layout, TreeShape tree, boolean modern, boolean rooted, TreeWood wood) {
        this.rooted=rooted;
        this.wood=wood;
        if(modern) { spiral(layout,tree); return; }
        List<Lookout> candidates=new ArrayList<>();
        var town=layout.village();
        List<double[]> targets=town==null ? layout.waterfallPoints()
            : List.of(new double[]{town.dock.x(),town.dock.z()});
        // A branch segment ending at a fork has at least two outgoing segments.
        for (var limb : tree.limbs) {
            if (limb.part()!=TreeShape.Part.BRANCH) continue;
            double x=limb.ax()+limb.vx(), y=limb.ay()+limb.vy(), z=limb.az()+limb.vz();
            if (y>tree.baseY+(TreeShape.TOP_Y-tree.baseY)*.72) continue;
            long arms=tree.limbs.stream().filter(b -> Math.abs(b.ax()-x)+Math.abs(b.ay()-y)+Math.abs(b.az()-z)<.01).count();
            if (arms<2) continue;
            Column fork=new Column((int)Math.floor(x),(int)Math.floor(z));
            int deck=(int)Math.ceil(y+limb.rb());
            double obstruction=Double.POSITIVE_INFINITY;
            for(double[] target:targets)
                obstruction=Math.min(obstruction,viewObstruction(tree,fork,deck,target,layout.waterY));
            candidates.add(new Lookout(fork,deck,obstruction));
        }
        candidates.sort(Comparator.comparingDouble(Lookout::obstruction).thenComparingInt(Lookout::height));
        for(var candidate:candidates) {
            for (int radius : new int[]{64,72,80,88,96}) for (boolean clockwise : new boolean[]{true,false}) {
                if (!tryRoute(layout,tree,candidate.fork,candidate.height,radius,clockwise)) continue;
                OldLandingPlan.Result river = town!=null ? town.landing(layout) : layout.abandoned();
                if (river==null || !overlaps(river)) return;
                chunks.clear();
                entryFloor=null;
                lookoutFloor=null;
            }
        }
    }

        // Sweep a two-by-two footprint. Only the two leading cells are new.
    private record Step(Column origin, Direction dir, boolean rise, double score, int distance) {}
    private static Column leading(Column origin, Direction d, int lane) {
        return new Column(origin.x+(d.getStepX()==0?lane:Math.max(0,d.getStepX())),
                          origin.z+(d.getStepZ()==0?lane:Math.max(0,d.getStepZ())));
    }

    private static boolean wood(TreeShape tree, Column c, int y) {
        for(var limb:tree.limbs) if(limb.contains(c.x,y,c.z)) return true;
        return false;
    }

    private static boolean clear(TreeShape tree, Column c, int y) {
        for(var l:tree.limbs) {
            if(c.x<l.minX() || c.x>l.maxX() || c.z<l.minZ() || c.z>l.maxZ() || y>l.maxY() || y+3<l.minY()) continue;
            for(int h=y;h<=y+3;h++) if(l.contains(c.x,h,c.z)) return false;
        }
        return true;
    }

    private static Column inward(BasinLayout l, Column p, int n) {
        double dx=l.treeX-p.x-.5, dz=l.treeZ-p.z-.5, r=Math.max(1,Math.hypot(dx,dz));
        return new Column(p.x+(int)Math.round(dx*n/r),p.z+(int)Math.round(dz*n/r));
    }

    private void spiral(BasinLayout l,TreeShape tree) {
        var town=l.village();
        var river=town==null?l.abandoned():town.landing(l);
        Terrain.Column ground=new Terrain.Column();
        int attempts=0;
        for(int i=0;i<96 && attempts<32;i++) {
            double a=l.treeAngle+i*2.39996323;
            for(int radius=55;radius<=73;radius+=3) {
                Column p=new Column((int)Math.floor(l.treeX+radius*Math.cos(a)),(int)Math.floor(l.treeZ+radius*Math.sin(a)));
                Terrain.plan(l,p.x,p.z,64,63,ground);
                if(ground.water!=Terrain.NONE || ground.kind!=Terrain.Kind.FLOOR || l.waterEdge(p.x,p.z,null)<3) continue;
                boolean ok=true;
                for(int u=0;u<2;u++) for(int v=0;v<2;v++)
                    if(!clear(tree,new Column(p.x+u,p.z+v),ground.y)) ok=false;
                if(!ok) continue;
                attempts++;
                for(int sign:new int[]{1,-1}) {
                    if(!climb(l,tree,p,ground.y,sign,true)
                        && (!rooted || !climb(l,tree,p,ground.y,sign,false))) continue;
                    if(river==null || !overlaps(river)) return;
                    chunks.clear();
                    entryFloor=lookoutFloor=null;
                }
                break;
            }
        }
    }

    private boolean climb(BasinLayout l, TreeShape tree, Column start,int base,int sign,boolean preferRoot) {
        Map<Column,Tile> path=new LinkedHashMap<>();
        Column p=start;
        for(int u=0;u<2;u++) for(int v=0;v<2;v++)
            path.put(new Column(p.x+u,p.z+v),new Tile(base,null));
        int y=base;
        Direction last=null;
        boolean stair=false;
        int run=0, flats=2, open=0;
        for(int i=0;i<420;i++) {
            double dx=p.x+1-l.treeX,dz=p.z+1-l.treeZ,r=Math.hypot(dx,dz);
            Step best=null;
            for(Direction d:Direction.Plane.HORIZONTAL) {
                if(stair && d!=last) continue;
                double along=sign*(dx*d.getStepZ()-dz*d.getStepX())/r;
                if(along<-.95) continue;
                Column q=p.move(d,1);
                boolean rise=(flats>=2 || last==d) && i>2 && run<3 && i%32>2 && y<tree.baseY+108;
                Column ahead=q.move(d,1);
                if(rise && (!clear(tree,leading(ahead,d,0),y+1) || !clear(tree,leading(ahead,d,1),y+1))) rise=false;
                int h=y+(rise?1:0);
                Column c=leading(q,d,0), b=leading(q,d,1);
                if(path.containsKey(c)||path.containsKey(b)||!clear(tree,c,h)||!clear(tree,b,h)) continue;
                int gap=1;
                while(gap<=12 && !wood(tree,inward(l,c,gap),h) && !wood(tree,inward(l,b,gap),h)) gap++;
                double nr=Math.hypot(q.x+1-l.treeX,q.z+1-l.treeZ);
                if(nr>79 || (h>tree.baseY+78 && gap>8)) continue;
                // Follow the shoulder of a root until the trunk comes within reach.
                int distance=gap;
                if(rooted && h<=tree.baseY+78) {
                    for(int depth=1;depth<distance && depth<=8;depth++)
                        if(wood(tree,c,h-depth)||wood(tree,b,h-depth)) distance=depth;
                    if(distance>8 && open>=9) continue;
                }
                double score=along*2.2+(d==last?.25:0)-.85*Math.abs(gap-2)-(h>tree.baseY+47?1.6:.65)*(nr-r);
                if(rooted && preferRoot && h<=tree.baseY+78)
                    score+=.85*Math.abs(gap-2)-1.1*Math.abs(distance-2)-.8*(nr-r);
                if(best==null || score>best.score) best=new Step(q,d,rise,score,distance);
            }
            if(best==null) return false;
            open=best.distance>8?open+1:0;
            p=best.origin;
            last=best.dir;
            stair=best.rise;
            run=stair?run+1:0;
            flats=stair?0:flats+1;
            if(stair) y++;
            for(int lane=0;lane<2;lane++)
                path.put(leading(p,last,lane),new Tile(y,stair?last:null));
            if(flats>=2 && y>=tree.baseY+100) {
                Column center=inward(l,p,rooted?-2:-1);
                int low=rooted?-2:-1, high=rooted?3:2;
                boolean fits=true;
                for(int u=low;u<=high;u++) for(int v=low;v<=high;v++) {
                    Column c=new Column(center.x+u,center.z+v);
                    if((path.containsKey(c) && path.get(c).ascent!=null) || !free(path,c,new Tile(y,null)) || !clear(tree,c,y)) fits=false;
                }
                if(!fits || !wood(tree,inward(l,p,7),y)) continue;
                for(int u=low;u<=high;u++) for(int v=low;v<=high;v++)
                    path.put(new Column(center.x+u,center.z+v),new Tile(y,null));
                entryFloor=new BlockPos(start.x,base,start.z);
                lookoutFloor=new BlockPos(p.x,y,p.z);
                lookoutCenter=new BlockPos(center.x,y,center.z);
                buildSpiral(l,tree,path,start);
                return true;
            }
        }
        return false;
    }

    private void buildSpiral(BasinLayout l,TreeShape tree,Map<Column,Tile> path,Column start) {
        Map<Column,Integer> rails=new LinkedHashMap<>();
        int index=0;
        for(var e:path.entrySet()) {
            Column c=e.getKey(); Tile t=e.getValue();
            put(c,t.y,t.ascent==null?wood.planks():
                wood.stairs().defaultBlockState().setValue(StairBlock.FACING,t.ascent));
            for(int k=1;k<=3;k++) put(c,t.y+k,Blocks.AIR.defaultBlockState());
            if(index++%8==0) support(l,tree,c,t.y-1,path);
            for(Direction d:Direction.Plane.HORIZONTAL) {
                Column edge=c.move(d,1);
                if(!path.containsKey(edge) && Math.abs(edge.x-start.x)+Math.abs(edge.z-start.z)>3)
                    rails.merge(edge,t.y,Math::max);
            }
        }
        int lights=0;
        for(var e:rails.entrySet()) {
            Column c=e.getKey(); int y=e.getValue();
            if(!wood(tree,c,y)) put(c,y,wood.planks());
            if(!wood(tree,c,y+1)) {
                put(c,y+1,wood.stripped());
                if(rooted && lights%27==9 && !wood(tree,c,y) && !wood(tree,c,y-1) && y>tree.baseY+15)
                    put(c,y-1,Blocks.HANGING_ROOTS.defaultBlockState());
                if(lights++%(rooted?16:32)==0 && !wood(tree,c,y+2)) put(c,y+2,Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    private void support(BasinLayout l,TreeShape tree,Column from,int y,Map<Column,Tile> path) {
        if(rooted && y<tree.baseY+65) {
            for(int depth=0;depth<=7;depth++) if(wood(tree,from,y-depth)) {
                for(int i=0;i<depth;i++) put(from,y-i,wood.beam());
                return;
            }
        }
        List<Column> beam=new ArrayList<>();
        Column c=from;
        for(int i=0;i<=9;i++) {
            if(wood(tree,c,y)) {
                for(Column b:beam) put(b,y,wood.beam());
                return;
            }
            Tile crossing=path.get(c);
            if(crossing!=null && crossing.y<=y) return;
            beam.add(c);
            double dx=l.treeX-c.x-.5, dz=l.treeZ-c.z-.5;
            c=c.move(Math.abs(dx)>Math.abs(dz)?(dx>0?Direction.EAST:Direction.WEST)
                :(dz>0?Direction.SOUTH:Direction.NORTH),1);
        }
    }

boolean overlaps(OldLandingPlan.Result river) {
        for(var writes:chunks.values()) for(var write:writes) {
            BlockPos p=write.getKey();
            if(river.reserved(p.getX(),p.getY(),p.getZ())) return true;
        }
        return false;
    }

    // Estimate the amount of tree between the lookout and the dock or nearest visible fall.
    private static double viewObstruction(TreeShape tree, Column fork, int deck, double[] target, int targetY) {
        double dx=target[0]-fork.x, dz=target[1]-fork.z, distance=Math.max(1,Math.hypot(dx,dz));
        int blocked=0;
        for(int step=4;step<distance && step<tree.canopyReach*2+16;step+=4) {
            double t=step/distance, x=fork.x+.5+t*dx, z=fork.z+.5+t*dz, y=deck+3+t*(targetY-deck-3);
            boolean opaque=false;
            for(var crown:tree.crowns) {
                double a=(x-crown.x())/crown.w(), b=(y-crown.y())/crown.h(), c=(z-crown.z())/crown.w();
                if(a*a+b*b+c*c<=1) { opaque=true; break; }
            }
            if(!opaque) for(var limb:tree.limbs)
                if(limb.contains((int)Math.floor(x),(int)Math.floor(y),(int)Math.floor(z))) { opaque=true; break; }
            if(opaque) blocked++;
        }
        return blocked;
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
                    if(l.contains(c.x,h,c.z)) anchor=Math.max(anchor,h);
                }
            }
        }
        int bridgeY=anchor+1;
        // The highest write is the third block of headroom above the bridge; deck+3 above only bounded the fork.
        if(bridgeY>deck+24 || bridgeY+3>319) return false;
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
            boolean cornerLanding=Math.abs(next.x-cx)>=radius-2 && Math.abs(next.z-cz)>=radius-2;
            boolean drop=!cornerLanding && i%2==1 && i%24>3;
            if(drop) y--;
            Tile tile=new Tile(drop ? y+1 : y,drop?travel.getOpposite():null);
            // One tile per column: a column the walk already uses at another height would be overwritten and cut the
            // walk. The loop stops after 7 x radius columns, less than one lap, but a corner can still come close.
            if(!free(path,next,tile) || !free(path,next.move(out.getOpposite(),1),tile)) return false;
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
                for(int k=1;k<=3;k++) if(l.contains(c.x,h+k,c.z)) return false;
            }
        }
        entryFloor=new BlockPos(entrance.x,y,entrance.z);
        lookoutFloor=new BlockPos(fork.x,bridgeY,fork.z);
        for(var e:path.entrySet()) {
            Column c=e.getKey(); Tile t=e.getValue();
            if ((Math.abs(c.x-cx)==radius && Math.floorMod(c.z-cz,16)==0)
                || (Math.abs(c.z-cz)==radius && Math.floorMod(c.x-cx,16)==0)
                || (t.y==bridgeY && Math.floorMod(Math.abs(dx)>Math.abs(dz) ? c.x-fork.x : c.z-fork.z,16)==8)) {
                brace(layout,tree,c,t.y,path);
            }
            put(c,t.y,t.ascent==null?wood.planks():wood.stairs().defaultBlockState().setValue(StairBlock.FACING,t.ascent));
            for(int k=1;k<=3;k++) put(c,t.y+k,Blocks.AIR.defaultBlockState());
            for(Direction d:Direction.Plane.HORIZONTAL) {
                Column edge=c.move(d,1);
                if(path.containsKey(edge) || Math.abs(edge.x-entrance.x)+Math.abs(edge.z-entrance.z)<=4) continue;
                put(edge,t.y,wood.planks());
                put(edge,t.y+1,wood.stripped());
            }
        }
        for(int a : new int[]{-2,2}) for(int b : new int[]{-2,2}) {
            Column foot=new Column(fork.x+a,fork.z+b);
            for(int h=bridgeY-1;h>=deck-16;h--) {
                boolean wood=false;
                for(var limb:tree.limbs) if(limb.contains(foot.x,h,foot.z)) { wood=true; break; }
                if(wood) break;
                put(foot,h,this.wood.beam());
            }
        }
        return true;
    }

    /** Whether column c can take tile: unused, or already at the same height (the bridge end and the inner corner). */
    private static boolean free(Map<Column,Tile> path, Column c, Tile tile) {
        Tile old=path.get(c);
        return old==null || old.y==tile.y;
    }

    private void brace(BasinLayout layout, TreeShape tree, Column from, int floor, Map<Column,Tile> path) {
        List<BlockPos> beam=new ArrayList<>();
        Column c=from;
        int y=floor-1;
        while(y>tree.baseY-12) {
            boolean anchored=false;
            for(var limb:tree.limbs) if(limb.contains(c.x,y,c.z)) { anchored=true; break; }
            if(!anchored && y<=tree.baseY+3) {
                Terrain.Column ground=new Terrain.Column();
                Terrain.plan(layout,c.x,c.z,64,63,ground);
                if(y<=ground.walkTop()) {
                    if(ground.water!=Terrain.NONE || ground.path || ground.kind!=Terrain.Kind.FLOOR) return;
                    anchored=true;
                }
            }
            if(anchored) {
                for(BlockPos p:beam) put(new Column(p.getX(),p.getZ()),p.getY(),wood.beam());
                return;
            }
            Tile crossing=path.get(c);
            if(crossing!=null && y>=crossing.y) return;
            beam.add(new BlockPos(c.x,y,c.z));
            // Alternate vertical and horizontal log segments; every joint shares a block face.
            if(beam.size()%2==0 || y<=tree.baseY+4) {
                y--;
            } else {
                double dx=layout.treeX-c.x, dz=layout.treeZ-c.z;
                Direction d=Math.abs(dx)>Math.abs(dz) ? (dx>0?Direction.EAST:Direction.WEST) : (dz>0?Direction.SOUTH:Direction.NORTH);
                c=c.move(d,1);
            }
        }
    }
    private void put(Column c,int y,BlockState state) {
        long key=net.minecraft.world.level.ChunkPos.asLong(c.x>>4,c.z>>4);
        chunks.computeIfAbsent(key,k -> new ArrayList<>()).add(Map.entry(new BlockPos(c.x,y,c.z),state));
    }
}
