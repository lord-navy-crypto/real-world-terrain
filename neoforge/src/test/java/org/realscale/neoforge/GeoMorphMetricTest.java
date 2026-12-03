package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Arrays;
final class GeoMorphMetricTest {
    @Test void catalogAndDistinctShapes(){
        assertEquals(72,GeoMorphMetric.Profile.values().length);
        for(var p:GeoMorphMetric.Profile.values()){
            var a=new GeoMorphMetric.Anchor(p,.4,1,1,77);
            double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
            for(int z=-800;z<=800;z+=31)for(int x=-800;x<=800;x+=31){
                double v=GeoMorphMetric.shape(a,x,z);assertTrue(Double.isFinite(v));min=Math.min(min,v);max=Math.max(max,v);
            }
            assertTrue(max-min>0.01,p.id());
        }
    }
    @Test void orderAndHeightBudget(){
        GeoMorphMetric.Environment env=(x,z)->new GeoMorphMetric.Context(.8,.6,-.1,.1,.7);
        var a=new GeoMorphMetric.Engine(77,env);var b=new GeoMorphMetric.Engine(77,env);
        for(int z=-25000;z<=25000;z+=997)for(int x=-25000;x<=25000;x+=991){
            double h=a.height(x,z,env.at(x,z));assertTrue(h>=-64&&h<=2031);
        }
        assertTrue(a.cachedAnchors()<=256);
        for(int x=30000;x>=-30000;x-=431)assertEquals(a.offset(x,-123),b.offset(x,-123),0);
    }
    @Test void drainageConservesRunoff(){
        double[] h=new double[49],r=new double[49];Arrays.fill(h,10);Arrays.fill(r,1);h[24]=1;
        var result=GeoMorphDrainage.solve(7,7,h,r);
        assertEquals(9,result.lakeDepth()[24],0);
        double total=0;for(int i=0;i<49;i++)if(result.receiver()[i]<0)total+=result.accumulatedRunoff()[i];
        assertEquals(49,total,1e-9);
    }
}
