package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphHydrology30Test {
    static double plateau(int x,int z){
        int gx=Math.floorDiv(x,128);
        return gx<-4?90:gx<=4?100:110;
    }
    @Test void flatOutletAndSeams(){
        var e=new GeoMorphHydrology30.Engine(GeoMorphHydrology30Test::plateau);
        var a=e.plan(-1,0);var b=e.plan(0,0);
        for(int x=-3;x<=3;x++)for(int z=-1;z<=16;z++){
            int i=a.node(x,z),j=b.node(x,z);
            assertEquals(a.height[i],b.height[j]);assertEquals(a.flat[i],b.flat[j]);
            assertEquals(a.count[i],b.count[j]);assertTrue(a.next[i]>=0);
            assertEquals(a.gx(a.next[i]),b.gx(b.next[j]));
            assertEquals(a.gz(a.next[i]),b.gz(b.next[j]));
            assertEquals(x-1,a.gx(a.next[i]));
        }
        int i=b.node(0,0);
        for(int k=0;k<5;k++){assertTrue(b.next[i]>=0);i=b.next[i];}
        assertEquals(90.0,b.height[i]);
    }
    @Test void localSpillAndDeepBasinPreservation(){
        var e=new GeoMorphHydrology30.Engine((x,z)->x==0&&z==0?90:100+2.0*x/128);
        var p=e.plan(0,0);int i=p.node(0,0);
        assertEquals(90.0,p.raw[i]);assertEquals(98.0,p.height[i]);
        assertTrue(p.next[i]>=0);assertEquals(-1,p.gx(p.next[i]));
        var deep=new GeoMorphHydrology30.Engine((x,z)->x==0&&z==0?40:100);
        var q=deep.plan(0,0);int j=q.node(0,0);
        assertEquals(40.0,q.height[j]);assertEquals(-1,q.next[j]);
        var flat=new GeoMorphHydrology30.Engine((x,z)->100);
        var r=flat.plan(0,0);int k=r.node(0,0);
        assertEquals(-1,r.next[k]);assertEquals(1,r.count[k]);
    }
    @Test void seamParityAndAcyclicMixedSurface(){
        GeoMorphHydrology30.Heights h=(x,z)->Math.floor(100+14*Math.sin(x/370.0)+8*Math.cos(z/241.0));
        var e=new GeoMorphHydrology30.Engine(h);
        var a=e.plan(-1,-1);var b=e.plan(0,0);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            int i=a.node(x,z),j=b.node(x,z);
            assertEquals(a.height[i],b.height[j]);assertEquals(a.flat[i],b.flat[j]);assertEquals(a.count[i],b.count[j]);
            if(a.next[i]>=0){assertTrue(b.next[j]>=0);assertEquals(a.gx(a.next[i]),b.gx(b.next[j]));assertEquals(a.gz(a.next[i]),b.gz(b.next[j]));}
            else assertEquals(-1,b.next[j]);
        }
        for(int i=0;i<b.next.length;i++){
            int j=b.next[i];if(j<0)continue;
            assertTrue(b.height[j]<b.height[i]||b.height[j]==b.height[i]&&b.flat[j]>=0&&b.flat[j]<b.flat[i]);
        }
    }
    @Test void boundedRawCacheAndOceanPreservation(){
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        var e=new GeoMorphHydrology30.Engine((x,z)->{calls.incrementAndGet();return plateau(x,z);});
        e.plan(0,0);int cold=calls.get();
        e.plan(1,0);int warm=calls.get()-cold;
        assertTrue(warm<cold/2);
        var s=e.sample(0,0,100);
        for(int i=1;i<=12;i++)e.plan(i,-i);
        assertEquals(s,e.sample(0,0,100));
        assertEquals(new GeoMorphHydrology29.Sample(-40,0,false),e.sample(0,0,-40));
    }
}
