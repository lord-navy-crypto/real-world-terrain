package org.realscale.neoforge;
/** Smooth static regional uplift/fold/foreland field; amplitudes are design
 * parameters, not measured plate velocities or a reconstructed tectonic history. */
public final class GeoMorphTectonics40 {
    private GeoMorphTectonics40(){}
    static double ease(double x){return GeoMorphMegaCaves40.ease(x);}
    public static double relief(int x,int z,double land,double erosion,double selector){
        if(land<=.16)return 0;
        double inland=ease((land-.16)/.28);
        double orientation=selector*.55;
        double cross=(x*.81+z*.586)+450*Math.sin((z-x)/6200.0+orientation);
        double along=(z*.81-x*.586);
        double province=.5+.5*Math.sin(cross/7600.0+Math.sin(along/13000.0)+orientation);
        double belt=ease((province-.40)/.55);
        double folds=.5+.5*Math.cos(cross/620.0+1.3*Math.sin(along/2100.0));
        double resistance=.35+.65*ease((erosion+.40)/1.15);
        double uplift=belt*(155+370*folds)*resistance;
        double foreland=-65*ease((.48-province)/.35);
        return inland*(uplift+foreland);
    }
}
