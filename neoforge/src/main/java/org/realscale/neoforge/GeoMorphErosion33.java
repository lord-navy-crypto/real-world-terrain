package org.realscale.neoforge;

/** Bounded static fluvial relief proxy; not time-evolved erosion or sediment mass balance. */
public final class GeoMorphErosion33 {
    static final double MAX_CUT=24,MAX_FILL=3,MAX_REACH=68;
    private GeoMorphErosion33(){}
    static double ease(double v){return GeoMorphHydrology31.ease(v);}
    /** Signed change relative to untouched terrain. Zero on channel, ocean and outside corridor. */
    static double relief(double original,double stage,double width,double distance,double slope,double flux){
        if(original<=0||stage<=0||distance<=width+4||distance>=width+MAX_REACH||flux<=0)return 0;
        double q=flux/GeoMorphHydrology31.UNIT;
        double magnitude=Math.sqrt(q/(q+24));
        double reach=24+40*magnitude;
        double d=distance-width-4;
        if(d>=reach)return 0;
        double window=ease(d/8)*(1-ease(d/reach));
        double grade=Math.max(0,slope);
        // Dimensionless analog of A^m S^n, with positive m,n.
        double power=Math.sqrt(q)*grade;
        double incision=MAX_CUT*ease(power/.8)*window;
        double slopeBlend=ease(grade/.15);
        double shelf=stage+2+(4+22*slopeBlend)*ease(d/reach);
        // Broad, smooth valley shoulders, no lowering below sea and no
        // arbitrary cutting of undissected plains.
        double excess=Math.max(0,original-shelf);
        double cut=Math.min(Math.min(incision,excess*window),Math.max(0,original-.5));
        if(cut>0)return -cut;
        // Low-gradient overbank relief proxy, only on already-dry near-stage
        // land. Not a mass-conserving sediment transport simulation.
        double fill=MAX_FILL*magnitude*(1-ease(grade/.035))*window;
        if(original<=stage+.5||original>=Math.min(stage+2,shelf))return 0;
        return Math.min(fill,Math.max(0,stage+2-original)*window)*ease(original-stage-.5)*ease(shelf-original);
    }
    static GeoMorphHydrology29.Sample apply(GeoMorphHydrology29.Sample river,double original,double cut,double fill){
        if(river.wet()||river.water()>0||original<=0)return river;
        double terrain=river.terrain();
        if(cut<0)terrain=Math.min(terrain,original+cut);
        else if(fill>0&&Math.abs(terrain-original)<.25)
            terrain=Math.max(terrain,original+fill);
        return terrain==river.terrain()?river:new GeoMorphHydrology29.Sample(terrain,river.water(),false);
    }
}
