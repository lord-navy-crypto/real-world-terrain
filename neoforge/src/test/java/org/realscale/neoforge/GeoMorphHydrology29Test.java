package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphHydrology29Test {
    static double height(int x,int z){return 550+.04*x+40*Math.cos(z/250.0)+20*Math.sin(x/400.0);}
    @Test void strictDescentAndSeamIdenticalAccumulation(){
        var engine=new GeoMorphHydrology29.Engine(GeoMorphHydrology29Test::height);
        var a=engine.plan(-1,0);var b=engine.plan(0,0);
        for(int x=-2;x<=2;x++)for(int z=0;z<16;z++){
            int i=a.node(x,z),j=b.node(x,z);
            assertEquals(a.height[i],b.height[j]);
            assertEquals(a.count[i],b.count[j]);
            if(a.next[i]>=0){
                assertTrue(a.height[a.next[i]]<a.height[i]);
                assertEquals(a.gx(a.next[i]),b.gx(b.next[j]));
                assertEquals(a.gz(a.next[i]),b.gz(b.next[j]));
            }else assertEquals(-1,b.next[j]);
        }
        assertTrue(java.util.Arrays.stream(a.count).max().orElse(0)>1);
    }
    @Test void deterministicEvictionAndOceanPreservation(){
        var e=new GeoMorphHydrology29.Engine(GeoMorphHydrology29Test::height);
        var a=e.sample(-1,0,height(-1,0));
        for(int i=1;i<12;i++)e.plan(i,-i);
        assertEquals(a,e.sample(-1,0,height(-1,0)));
        assertEquals(new GeoMorphHydrology29.Sample(-40,0,false),e.sample(0,0,-40));
    }
    @Test void slopeRiverAndClosedDepression(){
        var e=new GeoMorphHydrology29.Engine((x,z)->300+.05*x+.005*Math.abs(z));
        var a=e.sample(0,0,300);
        assertTrue(a.wet());assertTrue(a.terrain()<a.water());
        long normal=a.band(63),ext=a.band(-1905);
        assertNotEquals(0,normal);assertNotEquals(0,ext);
        assertEquals(1968,(int)normal-(int)ext);
        assertEquals(1968,(int)(normal>>32)-(int)(ext>>32));
        var lake=new GeoMorphHydrology29.Engine((x,z)->100+.00001*((double)x*x+(double)z*z));
        var p=lake.plan(0,0);int i=p.node(0,0);
        assertEquals(-1,p.next[i]);assertTrue(p.count[i]>1);
        assertTrue(lake.sample(0,0,100).wet());
    }
    @Test void flatTerrainDoesNotInventDrainage(){
        var e=new GeoMorphHydrology29.Engine((x,z)->200);
        var p=e.plan(0,0);assertEquals(-1,p.next[p.node(0,0)]);
        assertEquals(1,p.count[p.node(0,0)]);
        assertEquals(new GeoMorphHydrology29.Sample(200,0,false),e.sample(0,0,200));
    }
}
