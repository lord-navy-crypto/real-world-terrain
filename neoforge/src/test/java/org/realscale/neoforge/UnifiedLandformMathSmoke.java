package org.realscale.neoforge;
import java.util.HashSet;
final class UnifiedLandformMathSmoke {
    public static void main(String[] args) {
        var ids=new HashSet<String>(); var reached=new HashSet<Integer>();
        for(var p:UnifiedLandformMath.PROFILES){
            if(!ids.add(p.id()))throw new AssertionError("duplicate");
            double min=1e9,max=-1e9;
            for(int x=-12;x<=12;x++)for(int z=-12;z<=12;z++){
                double d=UnifiedLandformMath.shape(p,x*p.wavelength()/13,z*p.wavelength()/13);
                if(!Double.isFinite(d))throw new AssertionError(p.id());
                min=Math.min(min,d);max=Math.max(max,d);
            }
            if(max-min<.01)throw new AssertionError("flat "+p.id());
        }
        for(int x=-40;x<=40;x++)for(int z=-40;z<=40;z++)reached.add(UnifiedLandformMath.index(x,z));
        if(ids.size()!=72||reached.size()!=72)throw new AssertionError("coverage");
        for(int i=-8;i<=8;i++)for(int j=-8;j<=8;j++){
            double x=i*4096.0,z=j*4096.0+1234;
            double a=UnifiedLandformMath.delta(x-.00001,z,.5,-.2,.1,.5);
            double b=UnifiedLandformMath.delta(x+.00001,z,.5,-.2,.1,.5);
            if(Math.abs(a-b)>1e-5||Math.abs(a)>.258||Math.abs(b)>.258)throw new AssertionError("seam/bound");
            if(UnifiedLandformMath.delta(x,z,-.2,0,0,0)!=0)throw new AssertionError("ocean gate");
            double c=UnifiedLandformMath.delta(x,z,.5,-.2,.1,.5);
            if(c!=UnifiedLandformMath.delta(x,z,.5,-.2,.1,.5))throw new AssertionError("determinism");
        }
        System.out.println("72 candidates reachable, finite, bounded, shared-edge continuous");
    }
}
