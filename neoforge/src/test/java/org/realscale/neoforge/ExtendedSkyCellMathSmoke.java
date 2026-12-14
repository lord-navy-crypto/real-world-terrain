package org.realscale.neoforge;

import java.util.Arrays;

/** Exhaustive comparison of whole-cell fluid band against every constituent Y. */
public final class ExtendedSkyCellMathSmoke {
    private static void require(boolean test) {
        if(!test)throw new AssertionError("Extended sky cell proof");
    }
    public static void main(String[] args) {
        double[] values=new double[16*16*4];
        Arrays.fill(values,-0.5);
        require(ExtendedSkyCellMath.allNonPositive(values,16,4));
        values[values.length-1]=0.0;
        require(ExtendedSkyCellMath.allNonPositive(values,16,4));
        for(double invalid:new double[]{Double.MIN_VALUE,Double.NaN,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY}) {
            values[values.length-1]=invalid;
            require(!ExtendedSkyCellMath.allNonPositive(values,16,4));
        }
        require(!ExtendedSkyCellMath.allNonPositive(values,16,8));
        require(!ExtendedSkyCellMath.allNonPositive(null,16,4));
        int count=0;
        for(int y=-2032;y<=2031;y++)for(int height:new int[]{1,4,8,16}) {
            for(int surface:new int[]{Integer.MAX_VALUE,-2032,-1905,-1500,0,1500,2031}) {
                boolean bulk=ExtendedSkyCellMath.fluidBandSafe(y,y+height-1,surface);
                boolean individual=true;
                for(int dy=0;dy<height;dy++)
                    individual &= ExtendedSkyMath.skyAquiferSafe(y+dy,surface);
                require(bulk==individual);
                count++;
            }
        }
        // Floor division crosses grid boundaries correctly for negative coordinates.
        for(int x=-100;x<100;x++) for(int w=1;w<=16;w++) {
            int lo=ExtendedSkyMath.aquiferGridXZ(x),hi=ExtendedSkyMath.aquiferGridXZ(x+w-1);
            for(int dx=0;dx<w;dx++) {
                int grid=ExtendedSkyMath.aquiferGridXZ(x+dx);
                require(grid>=lo && grid<=hi);
            }
        }
        System.out.println("Extended sky cell proof: "+count+" bands PASS");
    }
}
