package org.realscale.neoforge;

/** Sea-relative, metre-native pre-mapping; only the new settings opt in.
 * The map is C2, identity near sea level, monotone and bounded. */
public final class GeoMorphElevation19 {
    public static final int LEGACY=0, THREE_REALMS=1, EXTENDED=2;
    public static final double OCEAN_CAP=111.0;
    private GeoMorphElevation19(){}
    static void validate(int mode){if(mode<0||mode>2)throw new IllegalArgumentException("unknown elevation mode");}
    static double landCap(int mode){return mode==EXTENDED?3800:1840;}
    static double landThreshold(int mode){return mode==EXTENDED?2200:1000;}
    static double compress(double h,double threshold,double cap){
        if(h<=threshold)return h;
        double span=cap-threshold;
        return threshold+span*Math.tanh((h-threshold)/span);
    }
    /** Two C2 saturation scales: retain nearshore relief and reserve depth
     * budget for abyssal regions instead of saturating at shelf depths. */
    static double ocean(double depth){
        if(depth<=12)return depth;
        double x=depth-12;
        return 12+29*Math.tanh(.99*x/29)+70*Math.tanh(.01*x/70);
    }
    public static double map(double altitude,int mode){
        validate(mode);
        if(!Double.isFinite(altitude))throw new IllegalArgumentException("non-finite altitude");
        if(mode==LEGACY)return altitude;
        return altitude<0?-ocean(-altitude):compress(altitude,landThreshold(mode),landCap(mode));
    }
    /** Heuristic shelf, continental slope, abyssal plain and deep-basin
     * potential; not a spatially reconstructed bathymetric survey. */
    static double rawOcean(double continental){
        double d=GeoMorphMetric.clamp(-continental,0,1);
        return -(118*d+4200*GeoMorphSmoothTransition.ease((d-.10)/.48)
                +1800*GeoMorphSmoothTransition.ease((d-.68)/.32)
                +2600*GeoMorphSmoothTransition.ease((d-.89)/.11));
    }
    /** Broad highland datum only: does not multiply measured local relief. */
    static double highlandDatum(double continental,double erosion){
        return 4800*GeoMorphSmoothTransition.ease((continental-.35)/.65)
                *GeoMorphSmoothTransition.ease((erosion-.15)/.85);
    }
}
