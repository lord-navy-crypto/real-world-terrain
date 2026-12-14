package org.realscale.neoforge;

/** Pure conservative bounds for the 1.21.1 preliminary-height/aquifer hot paths. */
public final class ExtendedSkyMath {
    private ExtendedSkyMath() {}
    public static double normalizedHeight(double height) {
        return Math.min(30.25,height+1.1*Math.max(0,height-2.0));
    }
    public static double preliminary(double normalizedAltitude,int y) {
        // Identical evaluation order and binary-representable constants as the old JSON gradient.
        double t=Math.max(0.0,Math.min(1.0,(y-(double)ExtendedVerticalMath.MIN_Y)/ExtendedVerticalMath.HEIGHT));
        double gradient=0.9921875+t*(-30.7578125-0.9921875);
        return (normalizedAltitude+gradient)+0.390625;
    }
    /** Highest cell boundary satisfying the vanilla strict threshold, or its sentinel. */
    public static int preliminaryY(double normalizedAltitude,int min,int height,int step) {
        int low=0,high=height/step,found=-1;
        while(low<=high) {
            int mid=(low+high)>>>1;
            if(preliminary(normalizedAltitude,min+mid*step)>0.390625) {
                found=mid; low=mid+1;
            } else high=mid-1;
        }
        return found<0?Integer.MAX_VALUE:min+found*step;
    }
    public static int aquiferGridXZ(int coordinate) { return Math.floorDiv(coordinate-5,16); }
    public static int minCenterY(int y) { return (Math.floorDiv(y+1,12)-1)*12; }
    public static int maxCenterY(int y) { return (Math.floorDiv(y+1,12)+1)*12+8; }
    public static boolean skyAquiferSafe(int y,int maxPreliminaryY) {
        int min=minCenterY(y);
        return y>=ExtendedVerticalMath.SEA_LEVEL && min>ExtendedVerticalMath.SEA_LEVEL
            && min>=-2048 && maxCenterY(y)<=2047
            && maxPreliminaryY!=Integer.MAX_VALUE && (long)min>(long)maxPreliminaryY+20;
    }
    /** Quart-aligned sample of one of six possible X or Z center quart positions. */
    public static int centerQuart(int grid,int index) {
        return (grid+index/3)*16+(index%3)*4;
    }
}
