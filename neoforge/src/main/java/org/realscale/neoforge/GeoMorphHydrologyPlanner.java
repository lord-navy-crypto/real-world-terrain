package org.realscale.neoforge;

/** Multi-resolution hydrology planning adapter. Elevations are sampled in
 * meters at an explicit horizontal spacing; no height resampling or vertical
 * compression occurs. Runoff is supplied by a future climate/water-balance
 * stage and is a relative accumulation weight until calibrated. */
public final class GeoMorphHydrologyPlanner {
    private GeoMorphHydrologyPlanner(){}
    public record Plan(int width,int height,int sampleSpacingMeters,double[] elevationMeters,
                       GeoMorphDrainage.Result drainage,int[] strahlerOrder){
        public Plan {
            long count=(long)width*height;
            if(width<3||height<3||count>65536||sampleSpacingMeters<1||sampleSpacingMeters>256
                    ||elevationMeters==null||elevationMeters.length!=count||drainage==null
                    ||strahlerOrder==null||strahlerOrder.length!=count
                    ||drainage.receiver().length!=count||drainage.accumulatedRunoff().length!=count
                    ||drainage.topologicalOrder().length!=count)
                throw new IllegalArgumentException("invalid hydrology plan result");
            for(double h:elevationMeters)if(!Double.isFinite(h))
                throw new IllegalArgumentException("non-finite metric elevation");
        }
    }
    /** Convert event rainfall/snowmelt and soil/ET losses into cell runoff
     * volume, then route it over the sampled one-meter-per-block terrain. */
    public static Plan planFromWaterBalance(GeoMorphMetric.Engine terrain,int originX,int originZ,
            int width,int height,int sampleSpacingMeters,double[] precipitationMm,double[] snowmeltMm,
            double[] infiltrationCapacityMm,double[] evapotranspirationMm){
        double[] runoff=GeoMorphWaterBalance.runoffVolumeM3(precipitationMm,snowmeltMm,
                infiltrationCapacityMm,evapotranspirationMm,sampleSpacingMeters);
        return plan(terrain,originX,originZ,width,height,sampleSpacingMeters,runoff);
    }
    public static Plan plan(GeoMorphMetric.Engine terrain,int originX,int originZ,
            int width,int height,int sampleSpacingMeters,double[] runoff){
        long count=(long)width*height;
        if(width<3||height<3||count>65536||sampleSpacingMeters<1||sampleSpacingMeters>256
                ||runoff.length!=count)throw new IllegalArgumentException("invalid hydrology plan budget");
        double[] elevations=new double[(int)count];
        for(int z=0;z<height;z++)for(int x=0;x<width;x++){
            int worldX=Math.addExact(originX,Math.multiplyExact(x,sampleSpacingMeters));
            int worldZ=Math.addExact(originZ,Math.multiplyExact(z,sampleSpacingMeters));
            elevations[z*width+x]=terrain.heightAt(worldX,worldZ);
        }
        GeoMorphDrainage.Result drainage=GeoMorphDrainage.solve(width,height,elevations,runoff);
        return new Plan(width,height,sampleSpacingMeters,elevations,drainage,
                GeoMorphDrainage.strahlerOrder(drainage));
    }
    public static Plan plan(GeoMorphMetric.Engine terrain,int originX,int originZ,
            int width,int height,int sampleSpacingMeters,double[] runoff,
            double[] externalSpillHeight,boolean[] openOutlet){
        long count=(long)width*height;
        if(width<3||height<3||count>65536||sampleSpacingMeters<1||sampleSpacingMeters>256
                ||runoff.length!=count||externalSpillHeight.length!=count||openOutlet.length!=count)
            throw new IllegalArgumentException("invalid hydrology plan budget");
        double[] elevations=new double[(int)count];
        for(int z=0;z<height;z++)for(int x=0;x<width;x++){
            int worldX=Math.addExact(originX,Math.multiplyExact(x,sampleSpacingMeters));
            int worldZ=Math.addExact(originZ,Math.multiplyExact(z,sampleSpacingMeters));
            elevations[z*width+x]=terrain.heightAt(worldX,worldZ);
        }
        GeoMorphDrainage.Result drainage=GeoMorphDrainage.solve(width,height,elevations,runoff,
                externalSpillHeight,openOutlet);
        return new Plan(width,height,sampleSpacingMeters,elevations,drainage,
                GeoMorphDrainage.strahlerOrder(drainage));
    }
}
