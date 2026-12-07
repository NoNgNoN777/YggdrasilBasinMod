package forest.yggdrasil;
import java.util.*;
public class TreeCheck {
 public static void main(String[] args){
    Set<String> pairs=new TreeSet<>();
    for(int gx=-2;gx<=2;gx++) for(int gz=-2;gz<=2;gz++) {
        var l=Basin.cell(12345,gx,gz).layout(12345);var t=l.tree();
        if(!t.crowns.equals(new TreeShape(l).crowns))throw new AssertionError("seed mismatch");
        for(var c:t.crowns) if(c.y()+c.h()>320||c.y()-c.h()<l.treeBaseY) throw new AssertionError("height "+c);
        if(pairs.add(t.form+" "+l.openMeadow))System.out.println(t.form+" open="+l.openMeadow+" tree="+(int)l.treeX+","+(int)l.treeZ+" crowns="+t.crowns.size());
    }
    if(pairs.size()!=6)throw new AssertionError(pairs);
 }
}
