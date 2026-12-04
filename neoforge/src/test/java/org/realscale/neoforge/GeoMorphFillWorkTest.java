package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphFillWorkTest {
    @Test void scopedSolidFlagsAreResetAcrossColumnsAndChunks(){
        var p=new GeoMorphSolidCells(4,-64,4);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++)p.observe(x,z,100);
        var w=new GeoMorphFillWork();
        assertFalse(w.select(0,0));
        w.setPlan(p);w.advance(0);
        assertTrue(w.select(0,0));assertTrue(w.isSolid());
        assertFalse(w.select(100,0));assertFalse(w.isSolid());
        w.advance(1);assertFalse(w.isSolid());
        assertTrue(w.select(0,1));assertEquals(2,w.skippedCells());
        w.reset();assertFalse(w.isSolid());assertEquals(0,w.skippedCells());
        w.advance(0);assertFalse(w.select(0,0));
    }
}
