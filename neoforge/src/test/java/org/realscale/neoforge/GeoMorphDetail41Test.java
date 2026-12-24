package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphDetail41Test {
    @Test void giantConesAreAttachedAndKeepCentralVoid(){
        var d=new GeoMorphCaveDetail41.Detail(.04,.04,0,1,0,false);
        assertTrue(d.solid(.1,-.76,100,70)>.6);
        assertTrue(d.solid(.1,.76,200,-70)>.6);
        assertEquals(0,d.solid(.1,0,150,70),1e-12);
        assertTrue(d.solid(.66,.0,180,0)>d.solid(.66,0,180,25));
    }
    @Test void pressureOutletIsNarrowAndRequiresInlandDryCarbonate(){
        long seed=8128;var e=new GeoMorphMegaCaves40.Engine(seed,(x,z)->1100,63,true);
        int found=0;
        for(int z=-384;z<384;z+=1)for(int x=-384;x<384;x+=1){
            if(!GeoMorphCaveDetail41.springCandidate(x,z))continue;
            var c=e.column(x,z,450,63,1,0,.4,0);
            if(c.detail()!=null&&c.detail().spring()>.12){
                assertTrue(c.strength(449)>.12);assertTrue(c.flooded(449));
                assertTrue(GeoMorphMegaCaves40.dynamicWater(c,449));
                assertEquals(0,e.column(x,z,450,63,.1,0,.4,0).detail().spring(),1e-12);
                assertEquals(0,e.column(x,z,450,63,1,0,.4,451L).detail().spring(),1e-12);
                found++;
            }
        }
        assertTrue(found>0&&found<500,"sparse synthetic pressure outlets "+found);
    }
    @Test void strongerRidgesAndCapacityLinkedDrySediment(){
        double min=1e6,max=-1e6;
        for(int x=-40000;x<40000;x+=173){
            double v=GeoMorphTectonics41.relief(x,1500,.8,.8,.15);
            min=Math.min(v,min);max=Math.max(v,max);
        }
        assertTrue(max-min>500);assertEquals(0,GeoMorphTectonics41.relief(1024,0,-.2,1,1),1e-12);
        assertTrue(GeoMorphSediment41.relief(350,100,10,35,.4,60000,0,.2)<-50);
        double a=GeoMorphSediment41.relief(101,100,10,35,.001,60000,0,.001);
        double b=GeoMorphSediment41.relief(101,100,10,35,.001,60000,2,.001);
        assertTrue(b>a&&a>=0&&b<=18);assertEquals(0,GeoMorphSediment41.relief(104,100,10,9,.001,60000,2,.001),1e-12);
    }
}
