package org.realscale.neoforge;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class GeoMorphExtreme21Test {
    @Test void independentCatalogAndPairPriors(){
        Set<String> ids=new HashSet<>();
        for(var p:GeoMorphProfile.values())assertTrue(ids.add(p.name().toLowerCase(Locale.ROOT)));
        for(var p:GeoMorphExtreme21.Profile.values())assertTrue(ids.add(p.id()),p.id());
        assertEquals(120,ids.size());
        int pairs=0;
        for(int i=0;i<120;i++)for(int j=i+1;j<120;j++){
            double s=GeoMorphAdjacency21.score(i,j);
            assertTrue(s>=0&&s<=1);assertEquals(s,GeoMorphAdjacency21.score(j,i),0);pairs++;
        }
        assertEquals(7140,pairs);
    }

    @Test void everyKernelProducesDistinctBoundedRelief(){
        Set<Long> signatures=new HashSet<>();
        for(var p:GeoMorphExtreme21.Profile.values()){
            double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
            double mappedMin=min,mappedMax=max;
            long sig=7;
            for(int i=-32;i<=32;i++)for(int j=-32;j<=32;j++){
                double h=GeoMorphExtreme21.shape(p,931,i*p.wavelength/24,j*p.wavelength/24,p.marine?-5000:500);
                assertTrue(Double.isFinite(h),p.id());
                assertTrue(p.marine?h<0:h>0,p.id());
                double normal=GeoMorphElevation19.map(h,1),extended=GeoMorphElevation19.map(h,2);
                assertTrue(normal>=-111&&normal<=1840);assertTrue(extended>=-111&&extended<=3800);
                min=Math.min(min,h);max=Math.max(max,h);
                mappedMin=Math.min(mappedMin,extended);mappedMax=Math.max(mappedMax,extended);
                sig=31*sig+Double.doubleToLongBits(h);
            }
            assertTrue(signatures.add(sig),p.id());
            assertTrue(max-min>100,p.id()+" relief="+(max-min));
            assertTrue(mappedMax-mappedMin>(p.marine?1:100),p.id()+" mapped relief="+(mappedMax-mappedMin));
            if(p==GeoMorphExtreme21.Profile.MEGACANYON){
                assertTrue(max-min>1500);assertTrue(mappedMax-mappedMin>1200);
            }
        }
    }
    @Test void deterministicRegionalSelectionAndSmoothSharedEdges(){
        var a=new GeoMorphExtreme21.Engine(8128);
        var b=new GeoMorphExtreme21.Engine(8128);
        Set<GeoMorphExtreme21.Profile> seen=EnumSet.noneOf(GeoMorphExtreme21.Profile.class);
        for(boolean sea:new boolean[]{false,true}){
            int size=sea?GeoMorphExtreme21.OCEAN_CELL:GeoMorphExtreme21.LAND_CELL;
            for(int i=-10;i<=10;i++)for(int j=-10;j<=10;j++){
                var anchor=GeoMorphExtreme21.anchor(8128,i,j,sea);
                if(anchor.strength()>0)seen.add(anchor.profile());
                double x=(double)i*size,z=(j+.37)*size;
                double h=sample(a,sea,x,z);
                assertEquals(h,sample(b,sea,x,z),0);
                double l=sample(a,sea,x-.25,z),r=sample(a,sea,x+.25,z);
                assertTrue(Math.abs((h-l)-(r-h))<.04,"x edge");
                double hx=sample(a,sea,z,x),lz=sample(a,sea,z,x-.25),rz=sample(a,sea,z,x+.25);
                assertTrue(Math.abs((hx-lz)-(rz-hx))<.04,"z edge");
            }
        }
        assertEquals(20,seen.size());
        assertEquals(500,a.land(12,23,500,.14,0,0),0);
        assertEquals(-50,a.ocean(12,23,-50,-.025),0);
    }
    private double sample(GeoMorphExtreme21.Engine e,boolean sea,double x,double z){
        return sea?e.ocean(x,z,-5000,-.8):e.land(x,z,500,.8,.3,-.8);
    }
}
