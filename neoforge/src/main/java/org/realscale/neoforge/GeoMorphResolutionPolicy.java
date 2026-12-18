package org.realscale.neoforge;

/** Explicit sample-spacing guard for the fundamental/explicit high-frequency
 * components. Nonlinear shaping is not band-limited; this is not a proof
 * of reconstruction or physical landform resolution. */
final class GeoMorphResolutionPolicy {
    private GeoMorphResolutionPolicy(){}
    static double frequencyMultiplier(GeoMorphProfile p){
        double factor=GeoMorphMetric.usesSecondOctave(p.group,p.variant)?2.7:1;
        if(p.group==8){
            if(p.variant==7)factor=Math.max(factor,8); // dune(q*4) includes second harmonic
            else if(p.variant==2)factor=Math.max(factor,2*Math.sqrt(2)); // diagonal dunes
            else if(p.variant!=5)factor=Math.max(factor,2);
        }
        if(p.group==3&&p.variant==6)factor=Math.max(factor,3); // distributary fan lobes
        return factor;
    }
    static double macroWavelength(GeoMorphProfile p,double jitteredMeters){
        return Math.max(jitteredMeters,GeoMorphMetric.MIN_RESOLVABLE_WAVELENGTH_METERS*frequencyMultiplier(p));
    }
}
