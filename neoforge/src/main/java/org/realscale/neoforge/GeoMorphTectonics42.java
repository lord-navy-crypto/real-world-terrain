package org.realscale.neoforge;
/** Bounded cross-belt incision and resistant strata; smooth inland taper.
 * A procedural terrain field rather than a time-resolved tectonic simulation. */
public final class GeoMorphTectonics42 {
    private GeoMorphTectonics42(){}
    public static double relief(int x,int z,double land,double erosion,double selector){
        double base=GeoMorphTectonics41.relief(x,z,land,erosion,selector);
        if(land<=.23)return base;
        double cross=.81*x+.586*z+720*Math.sin((z-x)/5900.0+selector);
        double along=.81*z-.586*x;
        double belt=GeoMorphMegaCaves40.ease((base-45)/230);
        double inland=GeoMorphMegaCaves40.ease((land-.23)/.3);
        double resistance=GeoMorphMegaCaves40.ease((erosion+.6)/1.4);
        double drainage=Math.pow(.5+.5*Math.cos(along/235+1.2*Math.sin(cross/580)),7);
        double strata=Math.sin(cross/125+.8*Math.sin(along/660));
        return base+inland*belt*(-(55+65*(1-resistance))*drainage+24*resistance*strata);
    }
}
