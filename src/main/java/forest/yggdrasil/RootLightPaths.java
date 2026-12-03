package forest.yggdrasil;

import java.util.*;

/** Bark-only trails on the union of the lower trunk and roots, indexed for independent chunk writes. */
final class RootLightPaths {
    record Voxel(int x, int y, int z) {
        double distance(Voxel b) { return Math.sqrt(square(x-b.x) + square(y-b.y) + square(z-b.z)); }
        private static double square(double d) { return d*d; }
    }
    private final Map<Long, Set<Voxel>> chunks = new HashMap<>();
    private static long key(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }
    Set<Voxel> inChunk(int x, int z) { return chunks.getOrDefault(key(x,z), Set.of()); }

    RootLightPaths(TreeShape tree, double cx, double cz) {
        Surface surface = new Surface(tree);
        int y = tree.baseY + 64;
        List<Voxel> anchors = new ArrayList<>();
        // Locate actual, exposed trunk lights at the join height, including the lean of the trunk.
        for (var l : tree.limbs) {
            if (l.part() != TreeShape.Part.TRUNK || y < l.minY() || y > l.maxY()) continue;
            for (int x=l.minX(); x<=l.maxX(); x++) for (int z=l.minZ(); z<=l.maxZ(); z++) {
                if (surface.isTrunkLight(l,x,y,z) && surface.exposed(x,y,z)) anchors.add(new Voxel(x,y,z));
            }
        }
        for (var root : tree.roots) {
            double x = cx + TreeShape.TRUNK_R * Math.cos(root.angle());
            double z = cz + TreeShape.TRUNK_R * Math.sin(root.angle());
            Voxel anchor = anchors.stream().min(Comparator.comparingDouble(v -> Math.hypot(v.x+.5-x,v.z+.5-z))).orElse(null);
            if (anchor == null) continue;
            Voxel arch = surface.top(root.archX(),root.archZ());
            Voxel tip = surface.top(root.footX(),root.footZ());
            if (arch == null || tip == null) continue;
            trace(surface,anchor,arch,cx,cz,Math.hypot(tip.x-cx,tip.z-cz));
            trace(surface,arch,tip,cx,cz,Math.hypot(tip.x-cx,tip.z-cz));
        }
    }

    private record Step(Voxel pos, double cost, double priority, Step parent) {}
    private void trace(Surface surface, Voxel start, Voxel goal, double cx, double cz, double reach) {
        var queue = new PriorityQueue<Step>(Comparator.comparingDouble(Step::priority));
        Map<Voxel,Double> best = new HashMap<>();
        queue.add(new Step(start,0,start.distance(goal),null));
        best.put(start,0.0);
        while (!queue.isEmpty()) {
            Step step = queue.remove();
            Voxel p = step.pos;
            if (step.cost > best.get(p)) continue;
            if (p.equals(goal)) {
                for (;step != null;step=step.parent) {
                    Voxel v = step.pos;
                    double out = Math.hypot(v.x-cx,v.z-cz) / reach;
                    // Past 85% of the root the vein breaks up into dashes, then fades out like a leaf vein.
                    if (out > .85 && Noise.unit(Noise.hash(0x524F4F54L, v.x * 31 + v.y, v.z)) < (out - .85) / .15 * .8) continue;
                    add(v);
                    // Three blocks wide at the shoulder, a single strand toward the foot.
                    if (Math.hypot(v.x-cx,v.z-cz) < reach * .65) {
                        for (int[] d : Surface.FACES) {
                            Voxel n = new Voxel(v.x+d[0],v.y+d[1],v.z+d[2]);
                            if (surface.exposed(n.x,n.y,n.z)) add(n);
                        }
                    }
                }
                return;
            }
            for (int dx=-1;dx<=1;dx++) for (int dy=-1;dy<=1;dy++) for (int dz=-1;dz<=1;dz++) {
                if ((dx|dy|dz)==0) continue;
                int x=p.x+dx,y=p.y+dy,z=p.z+dz;
                if (y < surface.tree.baseY || y > surface.tree.baseY+65 || !surface.exposed(x,y,z)) continue;
                Voxel n=new Voxel(x,y,z);
                double cost=step.cost+p.distance(n);
                if (cost >= best.getOrDefault(n,Double.POSITIVE_INFINITY)) continue;
                best.put(n,cost);
                queue.add(new Step(n,cost,cost+1.8*n.distance(goal),step));
            }
        }
    }

    private void add(Voxel v) {
        chunks.computeIfAbsent(key(v.x>>4,v.z>>4), k->new HashSet<>()).add(v);
    }

    /** Cache only visited lower-tree columns during planning; the chunk index retains only the finished trails. */
    private static final class Surface {
        static final int[][] FACES={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
        final TreeShape tree;
        final int low;
        final Map<Long,BitSet> columns=new HashMap<>();
        Surface(TreeShape tree){this.tree=tree;low=tree.baseY-2;}

        boolean exposed(int x,int y,int z) {
            if(!wood(x,y,z))return false;
            for(int[] d:FACES)if(!wood(x+d[0],y+d[1],z+d[2]))return true;
            return false;
        }
        boolean wood(int x,int y,int z) {
            if(y<low || y>low+70)return false;
            long id=key(x,z);
            BitSet column=columns.get(id);
            if(column==null){
                column=new BitSet(71);
                for(var l:tree.limbs){
                    if(x<l.minX()||x>l.maxX()||z<l.minZ()||z>l.maxZ())continue;
                    for(int h=Math.max(low,l.minY());h<=Math.min(low+70,l.maxY());h++)
                        if(sample(l,x,h,z,false))column.set(h-low);
                }
                columns.put(id,column);
            }
            return column.get(y-low);
        }
        Voxel top(double px,double pz) {
            int x=(int)Math.floor(px),z=(int)Math.floor(pz);
            for(int y=tree.baseY+64;y>=tree.baseY;y--)
                if(wood(x,y,z)&&!wood(x,y+1,z))return new Voxel(x,y,z);
            return null;
        }
        boolean isTrunkLight(TreeShape.Limb l,int x,int y,int z){return sample(l,x,y,z,true);}
        boolean sample(TreeShape.Limb l,int x,int y,int z,boolean light) {
            double px=x+.5-l.ax(),py=y+.5-l.ay(),pz=z+.5-l.az();
            double t=l.len2()==0?0:Math.clamp((px*l.vx()+py*l.vy()+pz*l.vz())/l.len2(),0,1);
            double ox=px-t*l.vx(),oy=py-t*l.vy(),oz=pz-t*l.vz();
            double d=ox*ox+oy*oy+oz*oz,r=l.ra()+(l.rb()-l.ra())*t;
            if(d>r*r)return false;
            return !light || d >= Math.pow(Math.max(0,r-1.1),2)
                && tree.trunkStreak(y,ox,oz)!=TreeShape.NO_GLOW;
        }
    }
}
