package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphColumnMemoTest {
    @Test void everyColumnInOneTileSurvivesAllHeightPasses(){
        var m=new GeoMorphColumnMemo(4);
        for(int z=-32;z<-16;z++)for(int x=-16;x<0;x++){
            assertFalse(m.lookup(x,z));m.store(x*1000.0+z);
        }
        for(int y=-64;y<2032;y+=16)
            for(int z=-32;z<-16;z++)for(int x=-16;x<0;x++){
                assertTrue(m.lookup(x,z));assertEquals(x*1000.0+z,m.value(),0);
            }
        assertEquals(1024,m.capacity());
    }
    @Test void collisionsNeverReturnWrongColumn(){
        var m=new GeoMorphColumnMemo(4);var rng=new java.util.Random(42);
        for(int i=0;i<100000;i++){
            int x=rng.nextInt(512)-256,z=rng.nextInt(512)-256;
            double expected=x*1000.0+z;
            if(m.lookup(x,z))assertEquals(expected,m.value(),0);
            else m.store(expected);
            assertTrue(m.lookup(x,z));assertEquals(expected,m.value(),0);
        }
    }
}
