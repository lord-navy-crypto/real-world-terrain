package org.realscale.neoforge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class GeoMorphVerticalBandTest {
    @Test void flatLandAndOceanSkipOnlyTopCells(){
        assertEquals(58,GeoMorphVerticalBand.retainedCells(-64,4,524,63,100));
        assertEquals(48,GeoMorphVerticalBand.retainedCells(-64,4,524,63,-55));
    }
    @Test void includesEveryCoreColumnAndAquiferHalo(){
        double h=GeoMorphVerticalBand.upperSurface(-32,16,-64,2031,
                (x,z)->x==-17&&z==31?810:x==-64&&z==-16?900:100);
        assertEquals(900,h,0);
        assertTrue(GeoMorphVerticalBand.retainedCells(-64,4,524,63,h)*4-64>h+64);
    }
    @Test void invalidBoundsKeepFullVanillaGeneration(){
        assertEquals(524,GeoMorphVerticalBand.retainedCells(-64,4,524,63,Double.NaN));
        assertEquals(524,GeoMorphVerticalBand.retainedCells(-64,4,524,63,2031));
        assertTrue(Double.isNaN(GeoMorphVerticalBand.upperSurface(0,0,-64,2031,(x,z)->-64)));
        assertTrue(Double.isNaN(GeoMorphVerticalBand.upperSurface(0,0,-64,2031,(x,z)->Double.NaN)));
    }
    @Test void noDuplicateCoreAndHaloProbes(){
        var seen=new java.util.HashSet<Long>();
        GeoMorphVerticalBand.upperSurface(-16,32,-64,2031,(x,z)->{
            assertTrue(seen.add(((long)(int)x<<32)|((int)z&0xffffffffL)));
            return 100;
        });
        assertEquals(681,seen.size());
    }
    @Test void negativeCoordinatesAndCellAlignment(){
        double h=GeoMorphVerticalBand.upperSurface(-48,-32,-64,2031,(x,z)->x==-33&&z==-17?199.5:60);
        assertEquals(199.5,h,0);
        for(int cell:new int[]{4,8,16}){
            int n=GeoMorphVerticalBand.retainedCells(-64,cell,2096/cell,63,h);
            assertTrue(-64+n*cell>=h+65);
            assertTrue(-64+(n-1)*cell<h+65);
        }
    }
}
