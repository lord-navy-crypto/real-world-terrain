package org.realscale.neoforge;
/** Multiscale static fold, fault scarp and dissected upland morphology.
 * This is a bounded artistic tectonic field, not a plate dynamics solver. */
public final class GeoMorphTectonics41 {
    private GeoMorphTectonics41(){}
    static double ease(double x){return GeoMorphMegaCaves40.ease(x);}
    public static double relief(int x,int z,double land,double erosion,double selector){
        if(land<=.16)return 0;
        double inland=ease((land-.16)/.28);
        double cross=.81*x+.586*z+720*Math.sin((z-x)/5900.0+selector);
        double along=.81*z-.586*x;
        double province=.5+.5*Math.sin(cross/7600+Math.sin(along/13000)+selector*.55);
        double belt=ease((province-.37)/.60),foreland=ease((.48-province)/.34);
        double phase=cross/700+1.7*Math.sin(along/2350);
        // Relatively narrow crests and asymmetric, steep fault scarps.
        double ridge=Math.pow(.5+.5*Math.cos(phase),3);
        double fault=ease((Math.sin(phase*.51+along/6900)+.15)/.45);
        double transverse=Math.pow(.5+.5*Math.cos(along/280+Math.sin(cross/880)),4);
        double resistance=.32+.68*ease((erosion+.4)/1.15);
        double uplift=belt*resistance*(130+555*ridge+105*fault+80*transverse);
        double dissection=belt*(1-.45*resistance)*(95+110*transverse)*(1-ridge);
        return inland*(uplift-dissection-95*foreland);
    }
}
