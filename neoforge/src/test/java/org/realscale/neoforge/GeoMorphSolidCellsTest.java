package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class GeoMorphSolidCellsTest {
    @Test void interiorLowPointPreventsUnsafeSkip(){
        var p=new GeoMorphSolidCells(4,-64,4);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++)
            p.observe(x,z,x==1&&z==1?0:200);
        assertFalse(p.solid(0,16,0)); // top Y=3, interior is only 0
        assertTrue(p.solid(1,16,0));
        assertTrue(p.solid(0,0,0));
        assertFalse(p.solid(4,0,0));
    }
    @Test void allColumnsMustBeKnownAndFinite(){
        var p=new GeoMorphSolidCells(4,-64,4);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++)
            if(x!=15||z!=15)p.observe(x,z,200);
        assertFalse(p.solid(0,0,0));
        p.observe(15,15,Double.NaN);
        assertFalse(p.solid(0,0,0));
        p.observe(15,15,200);
        assertFalse(p.solid(0,0,0));
    }
    @Test void precomputedCutoffsMatchTheOriginalPredicateExactly(){
        var random=new java.util.Random(9182);
        for(int trial=0;trial<25;trial++){
            var p=new GeoMorphSolidCells(4,-64,4);
            double[] floors=new double[16];
            java.util.Arrays.fill(floors,Double.POSITIVE_INFINITY);
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                double h=-55+random.nextDouble()*1860;
                p.observe(x,z,h);
                int cell=(z/4)*4+x/4;floors[cell]=Math.min(floors[cell],h);
            }
            for(int cz=0;cz<4;cz++)for(int cx=0;cx<4;cx++)for(int cy=0;cy<526;cy++){
                double top=-64+(cy+1L)*4-1;
                boolean expected=top<=floors[cz*4+cx]-2.0;
                assertEquals(expected,p.solid(cx,cy,cz),
                        "cutoff mismatch trial="+trial+" cell="+cx+","+cy+","+cz);
            }
        }
    }
    @Test void additionalColumnSamplesInvalidatePreparedCutoffs(){
        var p=new GeoMorphSolidCells(4,-64,4);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++)p.observe(x,z,200);
        assertTrue(p.solid(0,16,0));
        p.observe(0,0,-55);
        assertFalse(p.solid(0,16,0));
    }
    @Test void randomizedProofNeverClassifiesNonPositiveDensityAsSolid(){
        var random=new java.util.Random(77);
        for(int trial=0;trial<100;trial++){
            var p=new GeoMorphSolidCells(4,-64,4);
            double[] h=new double[256];
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                h[z*16+x]=-55+random.nextDouble()*1860;p.observe(x,z,h[z*16+x]);
            }
            for(int cz=0;cz<4;cz++)for(int cx=0;cx<4;cx++)
                for(int cy=0;cy<524;cy++)if(p.solid(cx,cy,cz))
                    for(int z=cz*4;z<cz*4+4;z++)for(int x=cx*4;x<cx*4+4;x++)
                        assertTrue(h[z*16+x]>(-64+(cy+1)*4-1));
        }
    }
}
