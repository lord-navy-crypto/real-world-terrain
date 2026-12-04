package org.realscale.neoforge;

/** Bounded event-scale erosion and sediment deposition proposal.
 * All elevations, erosion and deposition depths are meters; sediment loads
 * and exports are cubic meters. Coefficients require DEM/field calibration.
 * This class returns a proposal field and never mutates the source heightmap. */
public final class GeoMorphErosionModel {
    private GeoMorphErosionModel(){}
    public record Result(double[] slope,double[] erosionDepthMeters,
                         double[] depositionDepthMeters,double totalErodedM3,
                         double totalDepositedM3,double sedimentExportM3){}
    /** Return a separate candidate heightfield in meters. The input plan is
     * never mutated; out-of-dimension results are rejected rather than clamped. */
    public static double[] applyToHeightfield(GeoMorphHydrologyPlanner.Plan plan,Result result){
        int n=plan.width()*plan.height();
        if(result.erosionDepthMeters().length!=n||result.depositionDepthMeters().length!=n)
            throw new IllegalArgumentException("erosion result does not match source heightfield");
        double[] source=plan.elevationMeters(),candidate=new double[n];
        for(int i=0;i<n;i++){
            candidate[i]=source[i]-result.erosionDepthMeters()[i]+result.depositionDepthMeters()[i];
            if(!Double.isFinite(candidate[i])||candidate[i]<GeoMorphMetric.MIN_Y
                    ||candidate[i]>GeoMorphMetric.MAX_Y)
                throw new IllegalStateException("evolved metric height exceeds dimension budget");
        }
        return candidate;
    }
    public static Result simulate(GeoMorphHydrologyPlanner.Plan plan,double[] erodibility,
            double duration,double maxErosionDepthMeters,double transportCapacityCoefficient,
            double depositionFraction){
        long count=(long)plan.width()*plan.height();
        if(plan.width()<3||plan.height()<3||count>65536||plan.sampleSpacingMeters()<1
                ||plan.sampleSpacingMeters()>256||count!=plan.elevationMeters().length
                ||count!=plan.drainage().receiver().length
                ||count!=plan.drainage().accumulatedRunoff().length
                ||count!=plan.drainage().topologicalOrder().length
                ||count!=plan.strahlerOrder().length)
            throw new IllegalArgumentException("invalid hydrology plan");
        int width=plan.width(),height=plan.height(),n=(int)count;
        if(erodibility.length!=n||!Double.isFinite(duration)||duration<0
                ||!Double.isFinite(maxErosionDepthMeters)||maxErosionDepthMeters<0
                ||!Double.isFinite(transportCapacityCoefficient)||transportCapacityCoefficient<0
                ||!Double.isFinite(depositionFraction)||depositionFraction<0||depositionFraction>1)
            throw new IllegalArgumentException("invalid erosion model budget");
        double spacing=plan.sampleSpacingMeters(),area=spacing*spacing;
        double[] elevation=plan.elevationMeters(),slope=new double[n],erosion=new double[n];
        double[] deposition=new double[n],sediment=new double[n];
        double totalEroded=0,totalDeposited=0,export=0;
        for(int z=0;z<height;z++)for(int x=0;x<width;x++){
            int xm=Math.max(0,x-1),xp=Math.min(width-1,x+1);
            int zm=Math.max(0,z-1),zp=Math.min(height-1,z+1);
            double dx=(elevation[z*width+xp]-elevation[z*width+xm])/((xp-xm)*spacing);
            double dz=(elevation[zp*width+x]-elevation[zm*width+x])/((zp-zm)*spacing);
            int i=z*width+x;
            slope[i]=Math.hypot(dx,dz);
            double k=erodibility[i];
            if(!Double.isFinite(k)||k<0)throw new IllegalArgumentException("invalid erodibility");
            erosion[i]=GeoMorphDrainage.erosionMeters(
                    plan.drainage().accumulatedRunoff()[i],slope[i],k,duration,maxErosionDepthMeters);
            sediment[i]=erosion[i]*area;
            if(!Double.isFinite(sediment[i]))throw new IllegalArgumentException("eroded sediment volume overflow");
            totalEroded+=sediment[i];
        }
        int[] receiver=plan.drainage().receiver(),topology=plan.drainage().topologicalOrder();
        // Reverse priority-flood order is upstream-to-downstream because each
        // receiver was visited before the cell that drains into it.
        for(int k=n-1;k>=0;k--){
            int i=topology[k];
            double capacity=transportCapacityCoefficient
                    *Math.sqrt(plan.drainage().accumulatedRunoff()[i])*slope[i];
            if(!Double.isFinite(capacity))throw new IllegalArgumentException("sediment capacity overflow");
            double depositVolume=Math.max(0.0,sediment[i]-capacity)*depositionFraction;
            deposition[i]=depositVolume/area;
            totalDeposited+=depositVolume;
            double transported=sediment[i]-depositVolume;
            int downstream=receiver[i];
            if(downstream>=0){
                sediment[downstream]+=transported;
                if(!Double.isFinite(sediment[downstream]))throw new IllegalArgumentException("sediment load overflow");
            }else export+=transported;
        }
        if(!Double.isFinite(totalEroded)||!Double.isFinite(totalDeposited)||!Double.isFinite(export))
            throw new IllegalArgumentException("erosion budget overflow");
        return new Result(slope,erosion,deposition,totalEroded,totalDeposited,export);
    }
}
