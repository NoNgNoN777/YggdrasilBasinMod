package forest.yggdrasil;

import java.util.*;

/** Derived once, after village search has finished. Grid cells represent the lower corner of a two-block boat footprint. */
final class OldLandingPlan {
    private static final int[][] DIRECTIONS={{1,0},{-1,0},{0,1},{0,-1}};
    record Landing(int x,int z,int ax,int az,int y){
        boolean contains(int px,int pz){
            int dx=px-x,dz=pz-z,a=dx*ax+dz*az;
            return a>=0 && a<=7 && Math.abs(dx*az-dz*ax)<=2;
        }
    }
    /** A dry bank column to build on, with the horizontal unit direction (fx,fz) its front should face. */
    record Bank(int x, int y, int z, int fx, int fz) {}
    enum Turn { LANDMARK, LEFT, RIGHT, BACK }
    /** later: the flags stand before the junction rather than at it, so the turn comes at the next fork past them. */
    record Sign(Bank bank, boolean light, Turn turn, boolean later) {}
    record Flag(Sign sign, int at) {}
    record Result(String reason, Landing landing, Bank lectern, List<Sign> signs, Set<Cell> water) {
        boolean reserved(int x,int y,int z) {
            if(landing!=null) {
                if(y>=landing.y-7 && y<=landing.y+4 && landing.contains(x,z)) return true;
                if(y>=landing.y-2 && y<=landing.y+1 && water.contains(new Cell(x,z))) return true;
            }
            if(lectern!=null && x==lectern.x && z==lectern.z && y>=lectern.y-1 && y<=lectern.y+1) return true;
            for(var sign:signs) {
                Bank b=sign.bank;
                if(z==b.z && (x==b.x || !sign.light && x==b.x+1) && y>=b.y-1 && y<=b.y+2) return true;
            }
            return false;
        }
    }
    static Result survey(BasinLayout layout,VillageSite site){
        var channel=new Channel(layout,site);
        var goals=new HashSet<Cell>();
        boolean near=false;
        var creek=layout.creeks.get(site.portCreek);
        for(var root:layout.tree().roots){
            // 0.8.x/0.9.3 worlds: only arches by the town's own creek. 0.9.4: any arch with water beside it.
            int reach=layout.rules.landingReach();
            if(channel.network ? layout.waterEdge(root.archX(),root.archZ(),null)>reach
                : creek.distance(root.archX(),root.archZ(),null)>reach) continue;
            near=true;
            channel.addLandings(root,goals);
            channel.arches.add(new double[]{root.archX(),root.archZ()});
        }
        Bank lectern = channel.lecternBank();
        if(!near) return new Result("creek_outside_arch",null,lectern,List.of(),Set.of());
        if(goals.isEmpty()) return new Result("no_clear_turn",null,lectern,List.of(),Set.of());
        Landing landing=channel.connect(goals);
        return new Result(landing!=null?"landing":channel.reached?"no_warehouse_space":"channel_disconnected",landing,lectern,channel.signs,Set.copyOf(channel.water));
    }
    /**
     * An abandoned landing for a basin without a town (0.9.4 rules): on the bank under a root arch, the first spot by
     * distance from the arches where the landing fits, its front over water. Reached on foot; no route, signs or book
     * point to it. Null when none fits, and under the older rules.
     */
    static Result abandoned(BasinLayout layout) {
        if (!layout.rules.riverNetwork()) return null;
        var channel=new Channel(layout,null);
        int reach=layout.rules.landingReach();
        record Spot(Cell cell, double gap) {}
        for(var root:layout.tree().roots) {
            if(layout.waterEdge(root.archX(),root.archZ(),null)>reach) continue;
            List<Spot> water=new ArrayList<>();
            int cx=(int)Math.floor(root.archX()), cz=(int)Math.floor(root.archZ());
            for(int x=cx-reach-4;x<=cx+reach+4;x++) for(int z=cz-reach-4;z<=cz+reach+4;z++) {
                double gap=Math.hypot(x+.5-root.archX(),z+.5-root.archZ());
                if(gap>reach+4 || layout.waterEdge(x+.5,z+.5,null)>0) continue;
                water.add(new Spot(new Cell(x,z),gap));
            }
            water.sort(Comparator.comparingDouble(Spot::gap).thenComparingInt(s -> s.cell().x).thenComparingInt(s -> s.cell().z));
            for(var spot:water) for(int[] dir:DIRECTIONS) {
                var landing=new Landing(spot.cell().x,spot.cell().z,dir[0],dir[1],layout.waterY+1);
                if(channel.fits(landing) && channel.walkIn(landing)) return new Result("abandoned",landing,null,List.of(),Set.of());
            }
        }
        return null;
    }

    static Turn bearing(int dx,int dz,int nextX,int nextZ) {
        int dot=dx*nextX+dz*nextZ, cross=dx*nextZ-dz*nextX;
        if(dot<0 && -dot>=Math.abs(cross)) return Turn.BACK;
        if(cross==0 || Math.abs(cross)<dot/2.0) return Turn.LANDMARK;
        return cross>0 ? Turn.RIGHT : Turn.LEFT;
    }

    record Cell(int x, int z) {}
    record Decision(int flagAt, Turn turn) {}

    /**
     * Twin flags for the decision: on a bank beside the junction when one can take them, otherwise at the nearest
     * usable bank before it, still naming the turn but saying it comes later. bankAt(i) is the bank for route index i,
     * or null. Null when no bank from index 12 up to the junction can hold the flags.
     */
    static Flag placeFlag(Decision choice, java.util.function.IntFunction<Bank> bankAt) {
        Bank b=bankAt.apply(choice.flagAt());
        if(b!=null) return new Flag(new Sign(b,false,choice.turn(),false),choice.flagAt());
        for(int i=choice.flagAt()-4;i>=12;i-=4) {
            b=bankAt.apply(i);
            if(b!=null) return new Flag(new Sign(b,false,choice.turn(),choice.turn()!=Turn.LANDMARK),i);
        }
        return null;
    }

    static Decision decision(List<Cell> route, java.util.function.IntPredicate hasExit) {
        for(int i=12;i<route.size()-16;i+=3) {
            Cell p=route.get(i),before=route.get(i-10),after=route.get(i+10);
            Turn candidate=bearing(p.x-before.x,p.z-before.z,after.x-p.x,after.z-p.z);
            if(candidate!=Turn.LANDMARK && hasExit.test(i)) return new Decision(i-6,candidate);
        }
        return new Decision(route.size()/3,Turn.LANDMARK);
    }

    /** Survey on the existing creek, admitting a 16-block bank margin at harbours and lakes. */
    private static final class Channel {
        final BasinLayout layout;
        final VillageSite site;
        /** Route over the whole creek, pond and lake network (0.9.4 rules) rather than the town's creek alone. */
        final boolean network;
        final List<double[]> arches = new ArrayList<>();
        /** Most cells the network search may take before it gives up: a lake would otherwise flood it. */
        static final int SEARCH_LIMIT = 60000;
        final Map<Cell,Integer> depth = new HashMap<>();
        final Set<Cell> water = new HashSet<>();

        void reserve(int x,int z,int width) {
            for(int i=0;i<width;i++) for(int j=0;j<width;j++) water.add(new Cell(x+i,z+j));
        }
        final Terrain.Column column = new Terrain.Column();

        Channel(BasinLayout layout, VillageSite site) {
            this.layout = layout;
            this.site = site;
            this.network = layout.rules.riverNetwork();   // site is null for an abandoned landing: no route then
        }

        int clearance(int x, int z) {
            // An abandoned landing (site == null) never routes a boat; only fits and walkIn are used for it.
            if (site == null) throw new IllegalStateException("No boat route without a town");
            return depth.computeIfAbsent(new Cell(x,z), p -> {
                if (network) {
                    // Only columns that are, or border, water: dry ground never needs a terrain plan.
                    if (layout.waterEdge(x+.5,z+.5,null) > 1 && site.portEdge(x+.5,z+.5) > 1) return 0;
                } else {
                    var creek = layout.creeks.get(site.portCreek);
                    if (BasinLayout.edge(creek, x+.5,z+.5) > 16) return 0;
                }
                Terrain.plan(layout,x,z,70,63,column);
                int y = layout.waterY;
                if (column.water != y || column.y >= y) return 0;
                if (column.deck >= y && column.deck <= y+2) return 0;
                if (!network && column.deck == y+3 && Math.floorMod(x+z,7)==0) return 0;   // 0.9.4 hangs no lamp there
                var dock = site.dock;
                int dx = x-dock.x(), dz = z-dock.z();
                int along = dx*dock.ax()+dz*dock.az();
                if (along >= 0 && along <= dock.length() && Math.abs(dx*dock.az()-dz*dock.ax()) <= 1) return 0;
                if(obstructed(x,z,y,y+2)) return 0;
                return y-column.y;
            });
        }

        boolean obstructed(int x,int z,int low,int high){
                for (var log : layout.logs()) {
                    int a = log.alongX() ? x-log.x() : z-log.z(), r = log.alongX() ? z-log.z() : x-log.x();
                    if (a<0 || a>=log.len() || r<0 || r>=log.rows()) continue;
                    boolean bridge = log.wood()==BasinLayout.Log.BRIDGE;
                    int bottom = bridge ? log.deck() : layout.floorY(x+.5,z+.5)+1;
                    if (bridge && (a<3 || a>=log.len()-3)) bottom=Math.min(bottom,column.y+1);
                    if (bottom<=high && bottom+log.layers()>low) return true;
                }
                for (var crown : layout.tree().crowns) {
                    double dx=x+.5-crown.x(), dz=z+.5-crown.z();
                    double norm=(dx*dx+dz*dz)/(crown.w()*crown.w());
                    double remaining=1+.08*Math.sin(x*.47)*Math.cos(z*.37)-norm;
                    if(remaining<0) continue;
                    double h=crown.h()*Math.sqrt(remaining);
                    if(low<=crown.y()+h && high>=crown.y()-h) return true;
                }
                for (var limb : layout.tree().limbs) {
                    if(x<limb.minX() || x>limb.maxX() || z<limb.minZ() || z>limb.maxZ() || low>limb.maxY() || high<limb.minY()) continue;
                    for(int h=low;h<=high;h++){
                        double px=x+.5-limb.ax(), py=h+.5-limb.ay(), pz=z+.5-limb.az();
                        double t=limb.len2()==0?0:Noise.clamp((px*limb.vx()+py*limb.vy()+pz*limb.vz())/limb.len2(),0,1);
                        px-=t*limb.vx(); py-=t*limb.vy(); pz-=t*limb.vz();
                        double radius=limb.ra()+t*(limb.rb()-limb.ra());
                        if(px*px+py*py+pz*pz<=radius*radius) return true;
                    }
                }
            return false;
        }
        boolean reached;
        List<Sign> signs = List.of();

        Bank bank(int x, int z, int height, int fx, int fz) {
            Terrain.plan(layout,x,z,70,63,column);
            if(column.water!=Terrain.NONE || column.deck!=Terrain.NONE || column.path ||
                Math.abs(column.y-layout.waterY)>3 || site.pathDistance(x+.5,z+.5)<2.5 ||
                layout.walkDistance(x+.5,z+.5)<3 || layout.nearBoulder(x+.5,z+.5,2) ||
                obstructed(x,z,column.y+1,column.y+height)) return null;
            return new Bank(x,column.y+1,z,fx,fz);
        }

        /** Behind the pier on the land side; the reader stands towards the water, so the lectern faces along the pier. */
        Bank lecternBank() {
            var dock=site.dock;
            for(int side=2;side<=8;side++) for(int back=1;back<=10;back++) for(int sign:new int[]{1,-1}) {
                Bank b=bank(dock.x()-back*dock.ax()-sign*side*dock.az(),
                    dock.z()-back*dock.az()+sign*side*dock.ax(),2,dock.ax(),dock.az());
                if(b!=null) return b;
            }
            return null;
        }

        List<Sign> signs(List<Cell> route, Landing landing) {
            if(route.size()<24) return List.of();
            Decision choice=decision(route,i -> alternative(route,i));
            List<Sign> result=new ArrayList<>();
            Flag placed=placeFlag(choice,i -> bankNear(route,i,landing,false));
            Sign flag=placed==null ? null : placed.sign();
            int flagAt=placed==null ? choice.flagAt : placed.at();
            if(flag!=null) result.add(flag);
            Sign lamp=null;
            for(int i=route.size()-12;i>=flagAt+12 && lamp==null;i-=4) {
                Bank b=bankNear(route,i,landing,true);
                lamp=b==null ? null : new Sign(b,true,Turn.LANDMARK,false);
                if(lamp!=null && flag!=null && Math.hypot(lamp.bank.x-flag.bank.x,lamp.bank.z-flag.bank.z)<=10)
                    lamp=null;
            }
            if(lamp!=null) result.add(lamp);
            return List.copyOf(result);
        }

        boolean alternative(List<Cell> route,int i) {
            Cell p=route.get(i);
            for(var creek:layout.creeks) {
                if(creek==layout.creeks.get(site.portCreek) || BasinLayout.edge(creek,p.x+1,p.z+1)>1) continue;
                for(int[] dir:DIRECTIONS) {
                    int x=p.x+10*dir[0],z=p.z+10*dir[1];
                    if(BasinLayout.edge(creek,x+1,z+1)>0) continue;
                    boolean distinct=true;
                    for(int j=Math.max(0,i-20);j<=Math.min(route.size()-1,i+20);j++)
                        if(Math.hypot(x-route.get(j).x,z-route.get(j).z)<5) distinct=false;
                    if(!distinct) continue;
                    int steps=1;
                    while(steps<=10 && square(p.x+steps*dir[0],p.z+steps*dir[1],2,1)) steps++;
                    if(steps>10) return true;
                }
            }
            return false;
        }

        /** The nearest bank beside route index i that can take a lamp, or twin flags (two columns along X); it faces the water. */
        Bank bankNear(List<Cell> route,int i,Landing landing,boolean light) {
            if(i>=route.size()-1) return null;
            Cell p=route.get(i);
            for(int r=2;r<=18;r++) for(int[] dir:DIRECTIONS) {
                int x=p.x+r*dir[0], z=p.z+r*dir[1];
                if(landing.contains(x,z) || (!light && landing.contains(x+1,z))) continue;
                Bank b=bank(x,z,4,-dir[0],-dir[1]);
                if(b==null) continue;
                if(!light) {
                    Bank twin=bank(x+1,z,4,-dir[0],-dir[1]);
                    if(twin==null || twin.y!=b.y) continue;
                }
                return b;
            }
            return null;
        }
        /**
         * An abandoned landing is entered on foot through its open back: the column just behind it must be dry ground
         * no more than a block above or below the floor, with room to stand.
         */
        boolean walkIn(Landing d) {
            int x=d.x+8*d.ax, z=d.z+8*d.az;
            Terrain.plan(layout,x,z,70,63,column);
            if(column.water!=Terrain.NONE || column.deck!=Terrain.NONE) return false;
            int top=column.walkTop();
            return Math.abs(top-d.y)<=1 && !obstructed(x,z,top+1,top+2);
        }

        boolean fits(Landing d) {
            for(int a=0;a<=7;a++) for(int w=-2;w<=2;w++){
                int x=d.x+a*d.ax-w*d.az,z=d.z+a*d.az+w*d.ax;
                Terrain.plan(layout,x,z,70,63,column);
                if(column.y>d.y || column.y<d.y-7 || column.deck!=Terrain.NONE || column.path) return false;
                if(a<2 && (column.water!=layout.waterY || column.water<=column.y)) return false;
                if(obstructed(x,z,column.y+1,d.y+4)) return false;
            }
            return true;
        }

        boolean square(int x,int z,int width,int requiredDepth){
            for(int i=0;i<width;i++) for(int j=0;j<width;j++)
                if(clearance(x+i,z+j)<requiredDepth) return false;
            return true;
        }

        void addLandings(TreeShape.Root root, Set<Cell> goals){
            int cx=(int)Math.floor(root.archX()),cz=(int)Math.floor(root.archZ()), r=layout.rules.landingReach();
            for(int x=cx-r-3;x<=cx+r;x++) for(int z=cz-r-3;z<=cz+r;z++)
                if(Math.hypot(x+3-root.archX(),z+3-root.archZ())<=r && square(x,z,6,2))
                    goals.add(new Cell(x+2,z+2));
        }

        Landing connect(Set<Cell> goals){
            var d=site.dock;
            int mid=d.length()+3;
            int x=d.x()+mid*d.ax(),z=d.z()+mid*d.az();
            // Match the asymmetric [-3,+2] cross section of VillageSite.pier exactly.
            int x0=Integer.MAX_VALUE,z0=Integer.MAX_VALUE;
            for(int i=1;i<=6;i++) for(int w=-3;w<=2;w++){
                x0=Math.min(x0,d.x()+(d.length()+i)*d.ax()-w*d.az());
                z0=Math.min(z0,d.z()+(d.length()+i)*d.az()+w*d.ax());
            }
            if(!square(x0,z0,6,2)) return null;
            // The town's creek alone: breadth first, as in 0.9.1-0.9.3. The network: toward the nearest arch first,
            // ties broken by position so the route never depends on iteration order.
            Map<Cell,Double> toArch=new HashMap<>();
            java.util.function.ToDoubleFunction<Cell> h=c -> toArch.computeIfAbsent(c,k -> {
                double best=Double.POSITIVE_INFINITY;
                for(double[] a:arches) best=Math.min(best,Math.hypot(k.x+1-a[0],k.z+1-a[1]));
                return best;
            });
            Queue<Cell> queue=network
                ? new PriorityQueue<>(Comparator.comparingDouble(h).thenComparingInt(Cell::x).thenComparingInt(Cell::z))
                : new ArrayDeque<>();
            Map<Cell,Cell> parent=new HashMap<>();
            Cell start=new Cell(x,z); queue.add(start); parent.put(start,null);
            int taken=0;
            while(!queue.isEmpty()){
                var p=queue.remove();
                if(!square(p.x,p.z,2,1)) continue;
                if(network && ++taken>SEARCH_LIMIT) return null;
                if (goals.contains(p)) {
                    reached = true;
                    for(int[] dir : DIRECTIONS) {
                        Landing landing = new Landing(p.x+4*dir[0],p.z+4*dir[1],dir[0],dir[1],layout.waterY+1);
                        if(!fits(landing)) continue;
                        boolean free=true;
                        for(Cell q=p;q!=null && free;q=parent.get(q))
                            for(int i=0;i<2;i++) for(int j=0;j<2;j++)
                                if(landing.contains(q.x+i,q.z+j)) free=false;
                        if(free) {
                            List<Cell> route = new ArrayList<>();
                            for (Cell q=p; q!=null; q=parent.get(q)) route.add(q);
                            Collections.reverse(route);
                            reserve(x0,z0,6);
                            reserve(p.x-2,p.z-2,6);
                            for(Cell cell:route) reserve(cell.x,cell.z,2);
                            signs = signs(route,landing);
                            return landing;
                        }
                    }
                }
                for(int[] dir : DIRECTIONS) {
                    var next=new Cell(p.x+dir[0],p.z+dir[1]);
                    if(!parent.containsKey(next)){parent.put(next,p);queue.add(next);}
                }
            }
            return null;
        }
    }
}
