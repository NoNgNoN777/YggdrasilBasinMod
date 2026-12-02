package forest.yggdrasil;
import java.io.*; import java.util.*;
/** Dumps planned columns around a point: x z y water kind sheet log */
public class Dump {
  public static void main(String[] a) throws Exception {
    long seed=Long.parseLong(a[0]); Preview.FAKE=Preview.fakeBiomes(seed); BasinLayout.useBiomes(seed, Preview.FAKE);
    String mode=a[1]; int half=Integer.parseInt(a[2]); File out=new File(a[3]);
    BasinLayout pick=null; double cx=0,cz=0, dirx=0, dirz=0;
    outer: for(int gx=-6;gx<=6;gx++)for(int gz=-6;gz<=6;gz++){ BasinLayout l=BasinLayout.of(seed,Basin.cell(seed,gx,gz));
      if(mode.equals("sea") && l.seaFall!=null){ pick=l; cx=l.seaFall.x(); cz=l.seaFall.z(); dirx=l.seaFall.nx(); dirz=l.seaFall.nz(); break outer; }
      if(mode.equals("pass") && l.seaFall==null && !l.ramps.isEmpty() && l.wetDistance(l.ramps.get(0).ax(), l.ramps.get(0).az())>400){ pick=l; var r=l.ramps.get(0); cx=r.ax(); cz=r.az(); double n=Math.sqrt(r.len2()); dirx=r.dx()/n; dirz=r.dz()/n; break outer; }
      if(mode.equals("creek") && l.seaFall==null){ for(BasinLayout.Log g: l.logs()) if(g.wood()>=0 && g.len()>=8){ pick=l; cx=g.x(); cz=g.z(); dirx=1; dirz=0.3; break outer; } }
      if(mode.equals("logs") && l.seaFall==null){ for(BasinLayout.Log g: l.logs()) if(g.wood()<0){ pick=l; cx=g.x(); cz=g.z(); dirx=l.treeX-cx; dirz=l.treeZ-cz; double n=Math.hypot(dirx,dirz); dirx/=n; dirz/=n; break outer; } }
    }
    if(pick==null) throw new RuntimeException("none");
    double shift=a.length>4?Double.parseDouble(a[4]):0; cx+=dirx*shift; cz+=dirz*shift; int x0=(int)cx-half, z0=(int)cz-half; Terrain.Column c=new Terrain.Column();
    Set<Long> logCols=new HashMap<Long,Integer>().keySet(); Map<Long,String> logs=new HashMap<>();
    for(BasinLayout.Log g: pick.logs()) for(int i=0;i<g.len();i++)for(int r=0;r<g.rows();r++){int x=g.alongX()?g.x()+i:g.x()+r, z=g.alongX()?g.z()+r:g.z()+i; logs.put(((long)x<<32)|(z&0xffffffffL), (g.wood()<0?"L":"l")+g.layers()+(g.alongX()?"x":"z"));}
    try(PrintWriter w=new PrintWriter(out,"UTF-8")){
      w.printf(Locale.ROOT,"# %s %s at %.0f %.0f dir %.3f %.3f tree %.0f %.0f waterY %d style %s%n", mode, pick.typeName(), cx, cz, dirx, dirz, pick.treeX, pick.treeZ, pick.waterY, pick.style);
      for(int x=x0;x<x0+2*half;x++)for(int z=z0;z<z0+2*half;z++){ int t=Preview.fakeTop(pick.seed,x,z,false); Terrain.plan(pick,x,z,t,63,c);
        int wf=Terrain.waterfall(pick,x,z); int sp=wf==0?0:Terrain.springY(pick,x,z,63);
        String lg=logs.getOrDefault(((long)x<<32)|(z&0xffffffffL),"-");
        boolean seaw = Preview.FAKE.water(x,z)==2 && c.kind==Terrain.Kind.UNTOUCHED;
        w.printf(Locale.ROOT,"%d %d %d %d %s %d %d %s %d%n", x-x0, z-z0, c.y, c.water==Terrain.NONE?-999:c.water, c.kind, wf, sp, lg, seaw?1:(c.path?2:0)); }
    }
    System.out.println("ok "+pick.typeName()+" at "+(int)cx+","+(int)cz);
  }
}
