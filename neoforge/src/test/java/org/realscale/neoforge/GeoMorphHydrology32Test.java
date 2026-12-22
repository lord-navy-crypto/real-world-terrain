package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphHydrology32Test {
    static double basin(int x,int z){
        int a=Math.floorDiv(x,128),b=Math.floorDiv(z,128),r=Math.max(Math.abs(a),Math.abs(b));
        if(r==0)return 100;
        if(r==1)return 104;
        if(r==2)return a==2&&b==0?112:125;
        return 90-.25*a;
    }
    @Test void connectedBasinAndFlatWater(){
        var e=new GeoMorphHydrology32.Engine(GeoMorphHydrology32Test::basin);
        var l=e.lakeAt(0,0,100);assertNotNull(l);assertEquals(112.0,l.level);
        int cells=0;for(boolean wet:l.wet)if(wet)cells++;
        assertEquals(9,cells);
        for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++){
            var s=e.sample(x*128,z*128,basin(x*128,z*128));
            assertTrue(s.wet());assertEquals(112.0,s.water());assertEquals(basin(x*128,z*128),s.terrain());
        }
        assertNull(e.lakeAt(0,256,125));assertNull(e.lakeAt(512,0,89));
        for(int i=1;i<l.stage.length;i++)assertTrue(l.stage[i]<=l.stage[i-1]);
        assertTrue(l.stage[l.stage.length-1]<l.level);
        var outlet=e.sample(256,0,112);
        assertTrue(outlet.wet());assertEquals(112.0,outlet.water());assertTrue(outlet.terrain()<112);
    }
    @Test void seamAndEviction(){
        var e=new GeoMorphHydrology32.Engine(GeoMorphHydrology32Test::basin);
        var a=e.plan(-1,-1);var b=e.plan(0,0);
        assertTrue(a.lakes.stream().anyMatch(l->l.x==0&&l.z==0&&l.level==112));
        assertTrue(b.lakes.stream().anyMatch(l->l.x==0&&l.z==0&&l.level==112));
        var sample=e.sample(-1,-1,104);
        for(int i=1;i<10;i++)e.plan(i,-i);
        assertEquals(sample,e.sample(-1,-1,104));
        assertEquals(new GeoMorphHydrology29.Sample(-5,0,false),e.sample(0,0,-5));
    }
    @Test void noOceanOrUnboundedOrDeepLake(){
        var flat=new GeoMorphHydrology32.Engine((x,z)->100);
        assertTrue(flat.plan(0,0).lakes.isEmpty());
        var ocean=new GeoMorphHydrology32.Engine((x,z)->-10);
        assertTrue(ocean.plan(0,0).lakes.isEmpty());
        var deep=new GeoMorphHydrology32.Engine((x,z)->x==0&&z==0?10:100);
        assertNull(deep.lakeAt(0,0,10));
        var broad=new GeoMorphHydrology32.Engine((x,z)->100+.001*Math.hypot(x,z));
        assertNull(broad.lakeAt(0,0,100));
    }
    @Test void waterBandMatchesBothPresets(){
        var e=new GeoMorphHydrology32.Engine(GeoMorphHydrology32Test::basin);
        var s=e.sample(0,0,100);assertTrue(s.wet());
        long a=s.band(63),b=s.band(-1905);
        assertEquals(1968,(int)a-(int)b);assertEquals(1968,(int)(a>>32)-(int)(b>>32));
        assertEquals(174,(int)a);assertEquals(-1794,(int)b);
    }
}
