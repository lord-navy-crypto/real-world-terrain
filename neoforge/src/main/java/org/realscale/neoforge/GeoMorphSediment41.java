package org.realscale.neoforge;
/** Bounded regional sediment transport potential from contributing runoff,
 * upstream slope/capacity and downstream grade. Dimensionless, not a conserved
 * sediment mass or a time-evolving river simulation. */
public final class GeoMorphSediment41 {
    static final double MAX_REACH=90,MAX_CUT=96,MAX_FILL=18;
    private GeoMorphSediment41(){}
    static double ease(double x){return GeoMorphMegaCaves40.ease(x);}
    static double capacity(double flux,double slope){
        return Math.sqrt(Math.max(0,flux/GeoMorphHydrology31.UNIT))*Math.max(0,slope);
    }
    static double relief(double original,double stage,double width,double distance,double slope,double flux,double supply,double downstreamSlope){
        if(original<=0||stage<=0||distance<=width+4||distance>=width+MAX_REACH||flux<=0)return 0;
        double d=distance-width-4,q=flux/GeoMorphHydrology31.UNIT;
        double w=ease(d/10)*(1-ease(d/84));
        double power=capacity(flux,slope),down=capacity(flux,downstreamSlope);
        double grade=ease(slope/.28);
        double bench=stage+2+(7+22*grade)*ease(d/37)+(5+25*grade)*ease((d-40)/35);
        double incision=MAX_CUT*ease((power-.17*Math.max(0,supply))/.9)*w;
        double cut=Math.min(Math.min(incision,Math.max(0,original-bench)*w),Math.max(0,original-.5));
        if(cut>0)return -cut;
        double deposition=ease((Math.max(0,supply-down)+.35*Math.sqrt(q/(q+16)))/.9);
        double fill=MAX_FILL*deposition*(1-ease(slope/.045))*w;
        return Math.min(fill,Math.max(0,Math.min(stage+18,bench)-original)*w)*ease(original-stage-.5);
    }
}
