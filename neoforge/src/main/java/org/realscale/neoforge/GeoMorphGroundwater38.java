package org.realscale.neoforge;

/** Bounded static recharge shafts under an actually routed surface-water band.
 * This connects the existing carbonate passage, but is not a transient flow or
 * mass-conserving groundwater solver. No opening on dry land or ocean floor. */
public final class GeoMorphGroundwater38 {
    private GeoMorphGroundwater38(){}
    static double recharge(double karst,double channel,double cross,long band,double surface,int sea){
        if(band==0||surface<=sea+96||karst<=.6||channel>=.48||cross>=.48)return 0;
        int top=(int)band;
        if(top<surface-1||top>surface+64)return 0;
        return GeoMorphCoast37.ease((karst-.6)/.3)*(1-GeoMorphCoast37.ease(channel/.48))
                *(1-GeoMorphCoast37.ease(cross/.48));
    }
    static double shaft(double depth,double recharge){
        if(depth<0||depth>84||recharge<=.12)return 0;
        // Intersect the existing 72-block-depth carbonate tube. Restrict
        // lateral shaft footprint at the seeding column; no dry-land breach.
        return recharge*(1-GeoMorphCoast37.ease((depth-72)/12));
    }
    static double waterHead(double existing,double surface,long band,double recharge){
        return recharge>.12?Math.min((int)band+1,surface+64):existing;
    }
}
