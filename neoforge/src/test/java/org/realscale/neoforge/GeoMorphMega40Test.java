package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphMega40Test {
    @Test void alignedGiantRoomsAndConnectingGallery(){
        long seed=8128;double surface=900;int sea=63;
        var e=new GeoMorphMegaCaves40.Engine(seed);
        double[] a=GeoMorphMegaCaves40.center(seed,-1,0),b=GeoMorphMegaCaves40.center(seed,0,0);
        int open=0,wet=0;
        for(int z=(int)a[1]-65;z<=(int)a[1]+65;z+=5)for(int x=(int)a[0]-65;x<=(int)a[0]+65;x+=5){
            var c=e.column(x,z,surface,sea,.85,.05,.4,0);
            if(c.strength((int)(surface-a[2]))>.12)open++;
            for(int d=110;d<290;d+=10)if(c.flooded((int)surface-d)){wet++;break;}
        }
        assertTrue(open>250,"giant room footprint");assertTrue(wet>0,"wet lower floor");
        for(int k=0;k<=20;k++){
            double t=k/20.0;
            int x=(int)Math.round(a[0]+(b[0]-a[0])*t),z=(int)Math.round(a[1]+(b[1]-a[1])*t),y=(int)Math.round(surface-(a[2]+(b[2]-a[2])*t));
            assertTrue(e.column(x,z,surface,sea,.8,.1,.5,0).strength(y)>.5,"connector "+k);
        }
    }
    @Test void seaAndRoofGuardAndDualMode(){
        double[] a=GeoMorphMegaCaves40.center(2,1,-1);int x=(int)a[0],z=(int)a[1];
        for(int sea:new int[]{63,-1905}){
            var c=GeoMorphMegaCaves40.column(2,x,z,sea+500,sea,.9,.1,.2,0);
            assertEquals(0,c.strength(sea+490));assertEquals(0,c.strength(sea+8));
            assertTrue(c.strength((int)(sea+500-a[2]))>.5);
            var ocean=GeoMorphMegaCaves40.column(2,x,z,sea-10,sea,1,0,1,0);
            assertEquals(0,ocean.strength(sea-30));
        }
    }
    @Test void sedimentAndUpliftBounds(){
        assertEquals(0,GeoMorphTectonics40.relief(1024,0,-.2,1,1));
        double max=0,min=0;
        for(int x=-40000;x<40000;x+=511){double v=GeoMorphTectonics40.relief(x,1000,.8,.8,.1);max=Math.max(max,v);min=Math.min(min,v);}
        assertTrue(max>200&&max<=525);assertTrue(min>=-65);
        assertTrue(GeoMorphSediment40.relief(240,100,10,35,.25,40000)<0);
        assertTrue(GeoMorphSediment40.relief(102,100,10,35,.001,40000)>0);
        assertEquals(0,GeoMorphSediment40.relief(102,100,10,8,.001,40000));
    }
}
