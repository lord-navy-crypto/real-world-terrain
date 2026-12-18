package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorph100Test {
    @Test void all100ReachableInActualExpandedSelection(){
        var seen=java.util.EnumSet.noneOf(GeoMorphProfile.class);
        var climates=new GeoMorphMetric.Context[]{
            new GeoMorphMetric.Context(.08,0,0,0,0),new GeoMorphMetric.Context(.8,.6,0,0,0),
            new GeoMorphMetric.Context(.8,.2,0,0,0),new GeoMorphMetric.Context(.8,-.2,0,0,0),
            new GeoMorphMetric.Context(.8,.5,-.8,0,0),new GeoMorphMetric.Context(.8,-.5,-.8,0,0),
            new GeoMorphMetric.Context(.8,0,0,0,.9),new GeoMorphMetric.Context(.8,0,0,.4,-.9),
            new GeoMorphMetric.Context(.8,0,0,-.8,0)
        };
        for(var c:climates){
            var e=new GeoMorphMetric.Engine(4321,(x,z)->c,true,true);
            for(int az=-12;az<12;az++)for(int ax=-12;ax<12;ax++){
                var a=e.anchor(ax,az);seen.add(a.profile());
                int x=ax*GeoMorphMetric.CELL,z=az*GeoMorphMetric.CELL;
                assertEquals(GeoMorphMetric.shape(a,x,z),e.offset(x,z),1e-8);
                double h=e.heightAt(x+1741,z+2011);
                assertTrue(h>=GeoMorphMetric.MIN_Y&&h<=GeoMorphMetric.MAX_Y);
            }
        }
        assertEquals(java.util.EnumSet.allOf(GeoMorphProfile.class),seen);
    }
    @Test void expandedKernelSamplingBenchmark(){
        GeoMorphMetric.Environment env=(x,z)->new GeoMorphMetric.Context(.8,.6,0,0,Math.sin(x/10000.0));
        for(boolean expanded:new boolean[]{false,true}){
            var e=new GeoMorphMetric.Engine(78,env,true,expanded);
            double sum=0;
            for(int i=0;i<16000;i++)sum+=e.offset(i%128*4,i/128*4);
            long start=System.nanoTime();
            for(int i=0;i<65536;i++)sum+=e.offset(i%256*4-512,i/256*4-512);
            double ns=(System.nanoTime()-start)/65536.0;
            assertTrue(Double.isFinite(sum));
            System.out.printf(java.util.Locale.ROOT,"GEOMORPH_PROFILE_BENCH expanded=%s ns_per_sample=%.2f checksum=%.3f%n",expanded,ns,sum);
        }
    }
}
