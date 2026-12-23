package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphErosion33Test {
    @Test void slopeAndRunoffResponse(){
        double a=GeoMorphErosion33.relief(180,100,12,35,.05,4096);
        double b=GeoMorphErosion33.relief(180,100,12,35,.16,4096);
        double c=GeoMorphErosion33.relief(180,100,12,35,.16,32768);
        assertTrue(c<b&&b<a&&a<0);
        assertEquals(0.0,GeoMorphErosion33.relief(180,100,12,35,0,4096));
        assertTrue(GeoMorphErosion33.relief(101.5,100,12,35,0,32768)>0);
        assertEquals(0.0,GeoMorphErosion33.relief(99,100,12,35,0,32768));
    }
    @Test void boundedAndSmooth(){
        for(int d=0;d<150;d++)for(int h=1;h<250;h+=7){
            double v=GeoMorphErosion33.relief(h,100,20,d,.4,100000);
            assertTrue(v>=-24&&v<=3);
        }
        assertEquals(0.0,GeoMorphErosion33.relief(-4,100,20,35,.4,100000));
        assertEquals(0.0,GeoMorphErosion33.relief(180,100,20,24,.4,100000));
        assertEquals(0.0,GeoMorphErosion33.relief(180,100,20,88,.4,100000));
        assertTrue(Math.abs(GeoMorphErosion33.relief(180,100,20,24.01,.4,100000))<.001);
        assertTrue(Math.abs(GeoMorphErosion33.relief(180,100,20,87.99,.4,100000))<.001);
    }
    @Test void wetAndOceanProtected(){
        var wet=new GeoMorphHydrology29.Sample(98,100,true);
        assertEquals(wet,GeoMorphErosion33.apply(wet,110,-24,3));
        var sea=new GeoMorphHydrology29.Sample(-4,0,false);
        assertEquals(sea,GeoMorphErosion33.apply(sea,-4,-24,3));
        var dry=new GeoMorphHydrology29.Sample(140,0,false);
        assertEquals(130.0,GeoMorphErosion33.apply(dry,140,-10,3).terrain());
        assertEquals(142.0,GeoMorphErosion33.apply(dry,140,0,2).terrain());
    }
    @Test void actualEngineAndPriorVersion(){
        var h=(GeoMorphHydrology31.Heights)(x,z)->500+.08*x+.5*Math.abs(z);
        var e=new GeoMorphHydrology31.Engine(h);
        int changed=0,wet=0;
        for(int z=0;z<128;z++)for(int x=-128;x<=128;x+=16){
            double raw=h.at(x,z);
            var old=e.sample(x,z,raw);var newer=e.sample(x,z,raw,true);
            assertEquals(old,e.sample(x,z,raw,false));
            if(old.wet()){assertEquals(old,newer);wet++;}
            if(old.terrain()!=newer.terrain())changed++;
            assertEquals(old.water(),newer.water());
        }
        assertTrue(changed>0);assertTrue(wet>0);
        var lakeOld=new GeoMorphHydrology32.Engine(GeoMorphHydrology32Test::basin);
        var lakeNew=new GeoMorphHydrology32.Engine(GeoMorphHydrology32Test::basin,(x,z)->1024,true);
        assertEquals(lakeOld.sample(0,0,100),lakeNew.sample(0,0,100));
    }
}
