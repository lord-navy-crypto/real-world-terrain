package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphSurfaceScanTest {
    @Test void analyticalSearchMatchesFullVerticalScan(){
        var rng=new java.util.Random(123);
        for(int step:new int[]{4,8,16}){
            for(int i=0;i<5000;i++){
                double h=i<200?-64+i*step:-64+rng.nextDouble()*2095;
                if(h>2032)continue;
                java.util.function.IntToDoubleFunction d=y->(h-y)/128.0+.390625;
                int expected=Integer.MAX_VALUE;
                for(int y=2032;y>=-64;y-=step)if(d.applyAsDouble(y)>.390625){expected=y;break;}
                int actual=GeoMorphSurfaceScan.find(h,-64,2096,step,d);
                assertEquals(expected,actual,"height "+h+" step "+step);
            }
        }
    }
    @Test void invalidInputRequestsVanilla(){
        assertEquals(Integer.MIN_VALUE,GeoMorphSurfaceScan.find(Double.NaN,-64,2096,4,y->0));
        assertEquals(Integer.MIN_VALUE,GeoMorphSurfaceScan.find(100,-64,2096,4,y->1));
    }
}
