package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class GeoMorphSystem28Test {
    @Test void allPhysicalHeightsAndExtremeInputsPreserveCaveFloor(){
        for(int y=ExtendedVerticalMath.MIN_Y-32;y<=ExtendedVerticalMath.MAX_Y_EXCLUSIVE+32;y++)
            parity(y);
        for(int y:new int[]{Integer.MIN_VALUE,Integer.MAX_VALUE,-1000000,1000000})parity(y);
        var random=new java.util.Random(28);
        for(int i=0;i<100000;i++)parity(random.nextInt());
    }
    private static void parity(int y){
        double canonical=ExtendedVerticalMath.canonicalCaveY(y);
        assertEquals((int)Math.floor(canonical),ExtendedVerticalMath.canonicalCaveFloor(canonical));
    }
    @Test void independentProfilerSwitches(){
        assertFalse(DensityProfilePolicy28.cacheCounters(false,true,"true"));
        assertFalse(DensityProfilePolicy28.cacheCounters(true,false,null));
        assertTrue(DensityProfilePolicy28.cacheCounters(true,true,null));
        assertFalse(DensityProfilePolicy28.cacheCounters(true,true,"false"));
        assertTrue(DensityProfilePolicy28.cacheCounters(true,false,"true"));
    }
    @Test void emptyExtraMasksNeverTouch(){
        for(int y=-16;y<2000;y+=7)
            assertFalse(GrandOverworldCaveDesignV2.mayTouchColumn(-1234,y,5678,0));
    }
}
