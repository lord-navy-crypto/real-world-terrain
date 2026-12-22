package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphHydrology31Test {
    static double terrain(int x,int z){return Math.floor(100+30*Math.sin(x/550.)+22*Math.cos(z/371.));}
    static void brute(GeoMorphHydrology31.Plan p){
        int[] count=new int[p.next.length];long[] flux=new long[count.length];
        for(int i=0;i<count.length;i++){
            if(p.raw[i]<=0)continue;
            int j=i;
            for(int k=0;k<=GeoMorphHydrology31.HORIZON&&j>=0;k++){
                count[j]++;flux[j]+=p.runoff[i];j=p.next[j];
            }
        }
        assertArrayEquals(count,p.count);assertArrayEquals(flux,p.flux);
    }
    @Test void exactFiniteAccumulation(){
        var e=new GeoMorphHydrology31.Engine(GeoMorphHydrology31Test::terrain,(x,z)->256+Math.floorMod(x+z,1280));
        brute(e.plan(0,0));brute(e.plan(-1,1));
    }
    @Test void longerRiverAndClimateFlux(){
        var h=(GeoMorphHydrology31.Heights)(x,z)->4000+x/128.0;
        var e=new GeoMorphHydrology31.Engine(h,(x,z)->1024);
        var p=e.plan(0,0);int i=p.node(0,0);
        assertEquals(49,p.count[i]);assertEquals(49L*1024,p.flux[i]);
        var dry=new GeoMorphHydrology31.Engine(h,(x,z)->256);
        var q=dry.plan(0,0);int j=q.node(0,0);
        assertEquals(49,q.count[j]);assertEquals(49L*256,q.flux[j]);
        assertTrue(GeoMorphHydrology31.width(p.flux[i])>GeoMorphHydrology31.width(q.flux[j]));
        assertTrue(GeoMorphHydrology31.depth(p.flux[i])>GeoMorphHydrology31.depth(q.flux[j]));
        assertTrue(GeoMorphHydrology31.runoffUnits(1,0)>GeoMorphHydrology31.runoffUnits(-1,1));
        assertTrue(GeoMorphHydrology31.runoffUnits(0,0)>GeoMorphHydrology31.runoffUnits(0,1));
    }
    @Test void seamAndEviction(){
        var e=new GeoMorphHydrology31.Engine(GeoMorphHydrology31Test::terrain,(x,z)->512+Math.floorMod(x-z,1024));
        var a=e.plan(-1,-1);var b=e.plan(0,0);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            int i=a.node(x,z),j=b.node(x,z);
            assertEquals(a.height[i],b.height[j]);assertEquals(a.flat[i],b.flat[j]);
            assertEquals(a.count[i],b.count[j]);assertEquals(a.flux[i],b.flux[j]);
            if(a.next[i]<0)assertEquals(-1,b.next[j]);
            else {assertTrue(b.next[j]>=0);assertEquals(a.gx(a.next[i]),b.gx(b.next[j]));assertEquals(a.gz(a.next[i]),b.gz(b.next[j]));}
        }
        var first=e.sample(-1,1,terrain(-1,1));
        for(int k=1;k<=10;k++)e.plan(k,-k);
        assertEquals(first,e.sample(-1,1,terrain(-1,1)));
    }
    @Test void offshoreAndClosedBasin(){
        var e=new GeoMorphHydrology31.Engine((x,z)->x==0&&z==0?40:100);
        var p=e.plan(0,0);int i=p.node(0,0);
        assertEquals(40.0,p.height[i]);assertEquals(-1,p.next[i]);
        var ocean=new GeoMorphHydrology31.Engine((x,z)->-5,(x,z)->{throw new AssertionError("ocean runoff");});
        var q=ocean.plan(0,0);int j=q.node(0,0);
        assertEquals(0,q.count[j]);assertEquals(0L,q.flux[j]);
        assertEquals(new GeoMorphHydrology29.Sample(-5,0,false),ocean.sample(0,0,-5));
    }
}
