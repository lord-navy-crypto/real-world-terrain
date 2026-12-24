package org.realscale.neoforge;
/** Bounded, static stream-power/transport-capacity relief. Only dry valley
 * shoulders; water bands and lake beds stay under the existing routing model. */
public final class GeoMorphSediment40 {
    private GeoMorphSediment40(){}
    static double relief(double original,double stage,double width,double distance,double slope,double flux){
        if(original<=0||stage<=0||distance<=width+4||distance>=width+GeoMorphErosion33.MAX_REACH||flux<=0)return 0;
        double q=flux/GeoMorphHydrology31.UNIT,d=distance-width-4;
        double power=Math.sqrt(q)*Math.max(0,slope);
        double e=GeoMorphMegaCaves40.ease(d/10)*(1-GeoMorphMegaCaves40.ease(d/64));
        double terrace=stage+2+12*GeoMorphMegaCaves40.ease(d/30)+8*GeoMorphMegaCaves40.ease((d-35)/25);
        double cut=Math.min(42*GeoMorphMegaCaves40.ease(power/.8)*e,Math.max(0,original-terrace)*e);
        if(cut>0)return -Math.min(cut,Math.max(0,original-.5));
        double available=8*Math.sqrt(q/(q+24))* (1-GeoMorphMegaCaves40.ease(slope/.035))*e;
        // Raise dry low benches towards a depositional terrace, never a river.
        return Math.min(available,Math.max(0,Math.min(stage+8,terrace)-original)*e)
                *GeoMorphMegaCaves40.ease(original-stage-.5);
    }
}
