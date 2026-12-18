package org.realscale.neoforge;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class GeoMorphAirCellsTest {
    private static GeoMorphAirCells plan(java.util.function.DoubleBinaryOperator height){
        var p=new GeoMorphAirCells();
        GeoMorphVerticalBand.upperSurface(0,0,-64,2031,(x,z)->{
            double h=height.applyAsDouble(x,z);p.observe((int)x,(int)z,h);return h;
        });
        p.seal(63);return p;
    }
    @Test void remotePeakOnlyBlocksAirProofWhereAquiferCanReachIt(){
        var p=plan((x,z)->x==24&&z==24?1000:100);
        assertTrue(p.air(0,58,0,-64));
        assertFalse(p.air(3,58,3,-64));
        assertTrue(p.air(3,283,3,-64));
        assertFalse(p.air(0,57,0,-64));
    }
    @Test void missingHaloInvalidatesAirProof(){
        var p=new GeoMorphAirCells();
        for(int z=0;z<16;z++)for(int x=0;x<16;x++)p.observe(x,z,100);
        p.seal(63);
        assertFalse(p.air(0,500,0,-64));
    }
    @Test void everyCandidateQuartProbeIsIncluded(){
        var rng=new java.util.Random(42);
        for(int trial=0;trial<30;trial++){
            double[][] h=new double[81][81];
            for(int z=0;z<81;z++)for(int x=0;x<81;x++)h[z][x]=100+rng.nextDouble()*1600;
            var p=plan((x,z)->h[(int)z+32][(int)x+32]);
            for(int cz=0;cz<4;cz++)for(int cx=0;cx<4;cx++)
                for(int cy=0;cy<524;cy++)if(p.air(cx,cy,cz,-64)){
                    int y=-64+4*cy;
                    for(int z=cz*4;z<cz*4+4;z++)for(int x=cx*4;x<cx*4+4;x++){
                        assertTrue(y>h[z+32][x+32]+64);
                        for(int dz=0;dz<=1;dz++)for(int dx=0;dx<=1;dx++)
                            for(int oz=0;oz<=8;oz+=4)for(int ox=0;ox<=8;ox+=4){
                                int qx=(Math.floorDiv(x-5,16)+dx)*16+ox;
                                int qz=(Math.floorDiv(z-5,16)+dz)*16+oz;
                                assertTrue(y>h[qz+32][qx+32]+64);
                            }
                    }
                }
        }
    }
}
