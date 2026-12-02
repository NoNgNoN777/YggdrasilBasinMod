package forest.yggdrasil;
import java.io.*; import java.util.*;
/** Cross-section through a plain stretch of rim: s y top water kind (s<0 inside the basin). */
public class Profile { public static void main(String[] a) throws Exception {
  long seed=Long.parseLong(a[0]); Preview.FAKE=Preview.fakeBiomes(seed); BasinLayout.useBiomes(seed, Preview.FAKE);
  Terrain.Column c=new Terrain.Column();
  for(int gx=-6;gx<=6;gx++)for(int gz=-6;gz<=6;gz++){ BasinLayout l=BasinLayout.of(seed,Basin.cell(seed,gx,gz)); if(l.seaFall!=null) continue;
    for(int k=0;k<48;k++){ double[] e=l.edgeFromTree(k*Math.PI/24); double dx=e[0]-l.treeX,dz=e[1]-l.treeZ,n=Math.hypot(dx,dz); dx/=n; dz/=n;
      if(l.wetDistance(e[0],e[1])<300||l.waterfallDistance(e[0],e[1])<200||l.onRamp(e[0],e[1],120)) continue;
      int t=Preview.fakeTop(l.seed,(int)e[0],(int)e[1],false); if(l.crestY(e[0],e[1],63)<86) continue;
      try(PrintWriter w=new PrintWriter(new File(a[1]),"UTF-8")){ w.println("# "+l.typeName()+" style "+l.style);
        for(int s=-110;s<=210;s++){int x=(int)Math.floor(e[0]+dx*s),z=(int)Math.floor(e[1]+dz*s);int top=Preview.fakeTop(l.seed,x,z,false);Terrain.plan(l,x,z,top,63,c);
          w.println(s+" "+c.y+" "+top+" "+(c.water==Terrain.NONE?-999:c.water)+" "+c.kind);} }
      System.out.println("ok "+l.typeName()); return; }}
}}
