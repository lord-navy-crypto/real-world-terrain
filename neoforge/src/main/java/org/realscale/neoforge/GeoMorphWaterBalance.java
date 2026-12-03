package org.realscale.neoforge;

/** Event-scale water balance in metric units. Inputs are millimeters per
 * event; output is cubic meters of effective runoff per planning cell.
 * Soil capacity and climate inputs must come from separately calibrated maps. */
public final class GeoMorphWaterBalance {
    private GeoMorphWaterBalance(){}
    public static double[] runoffVolumeM3(double[] precipitationMm,double[] snowmeltMm,
            double[] infiltrationCapacityMm,double[] evapotranspirationMm,int cellSpacingMeters){
        int n=precipitationMm.length;
        if(n==0||n>65536||snowmeltMm.length!=n||infiltrationCapacityMm.length!=n
                ||evapotranspirationMm.length!=n||cellSpacingMeters<1||cellSpacingMeters>256)
            throw new IllegalArgumentException("invalid water-balance grid");
        double area=(double)cellSpacingMeters*cellSpacingMeters;
        double[] runoff=new double[n];
        for(int i=0;i<n;i++){
            double p=precipitationMm[i],snow=snowmeltMm[i],infiltration=infiltrationCapacityMm[i],evap=evapotranspirationMm[i];
            if(!Double.isFinite(p)||p<0||!Double.isFinite(snow)||snow<0
                    ||!Double.isFinite(infiltration)||infiltration<0||!Double.isFinite(evap)||evap<0)
                throw new IllegalArgumentException("water-balance inputs must be finite non-negative millimeters");
            double effective=Math.max(0.0,p+snow-infiltration-evap);
            runoff[i]=effective*0.001*area;
            if(!Double.isFinite(runoff[i]))throw new IllegalArgumentException("runoff volume overflow");
        }
        return runoff;
    }
}
