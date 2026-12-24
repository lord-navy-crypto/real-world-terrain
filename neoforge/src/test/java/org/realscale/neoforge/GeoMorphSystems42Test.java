package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphSystems42Test {
    @Test void routedBudgetConservesAndReachesMultipleEdges(){
        int[] next={1,2,3,4,5,-1};
        double[] h={120,100,80,60,40,0};
        int[] runoff={1024,0,0,0,0,0};
        var b=GeoMorphSediment42.route(next,h,runoff,6,128);
        assertTrue(b.received()[3]>0);
        assertTrue(b.exported()>0);
        assertEquals(b.generated(),b.deposited()+b.exported()+b.mobile(),1e-10);
        assertTrue(b.retained()[1]>0);
        var repeat=GeoMorphSediment42.route(next,h,runoff,6,128);
        assertArrayEquals(b.received(),repeat.received(),0);
    }
    @Test void flatBasinRetainsAndFiniteHorizon(){
        int n=30;int[] next=new int[n],runoff=new int[n];double[] height=new double[n];
        for(int i=0;i<n;i++){next[i]=i+1;height[i]=100;}next[n-1]=-1;
        height[0]=150;runoff[0]=1024;
        var b=GeoMorphSediment42.route(next,height,runoff,n,128);
        assertTrue(b.mobile()>0);assertEquals(0,b.received()[13],0);
        assertEquals(b.generated(),b.deposited()+b.exported()+b.mobile(),1e-10);
        var sink=GeoMorphSediment42.route(new int[]{1,-1},new double[]{120,100},new int[]{1024,0},2,128);
        assertEquals(sink.generated(),sink.deposited(),1e-10);
    }
    @Test void rechargeConnectsToChamberAndLegacyIsUnchanged(){
        var old=new GeoMorphMegaCaves40.Engine(8128,(x,z)->600,63,true);
        var newer=new GeoMorphMegaCaves40.Engine(8128,(x,z)->600,63,true,true);
        int found=0;
        for(int z=-512;z<512;z+=2)for(int x=-512;x<512;x+=2){
            if(Math.abs(Math.sin(x/47.0))>=.10||Math.abs(Math.sin(z/53.0))>=.10)continue;
            var c=newer.column(x,z,600,63,1,0,.4,575L);
            if(c.cascadeBottom()>140){
                found++;
                assertEquals(-1,old.column(x,z,600,63,1,0,.4,575L).cascadeBottom(),0);
                for(int d=34;d<c.cascadeBottom()-2;d++){
                    assertTrue(c.strength(600-d)>.12);assertTrue(c.flooded(600-d));
                }
            }
        }
        assertTrue(found>0);
    }
    @Test void routedSedimentMatchesAcrossSignedPlanSeams(){
        GeoMorphHydrology31.Heights h=(x,z)->Math.floor(200+70*Math.sin(x/550.)+55*Math.cos(z/371.));
        GeoMorphHydrology31.Runoff q=(x,z)->512+Math.floorMod(x-z,1024);
        var a=new GeoMorphHydrology31.Plan(-1,-1,h,q);var b=new GeoMorphHydrology31.Plan(0,0,h,q);
        var aa=a.routed();var bb=b.routed();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            int i=a.node(x,z),j=b.node(x,z);
            assertEquals(aa.received()[i],bb.received()[j],0);
            assertEquals(aa.retained()[i],bb.retained()[j],0);
        }
        assertSame(aa,a.routed());
    }
    @Test void terrainIsCoastSafeAndBounded(){
        double max=0;
        for(int x=-40000;x<40000;x+=173){
            assertEquals(0,GeoMorphTectonics42.relief(x,1500,-.2,.8,.15),0);
            double d=GeoMorphTectonics42.relief(x,1500,.8,.8,.15)-GeoMorphTectonics41.relief(x,1500,.8,.8,.15);
            assertTrue(Math.abs(d)<=145);max=Math.max(max,Math.abs(d));
        }
        assertTrue(max>20);
    }
}
