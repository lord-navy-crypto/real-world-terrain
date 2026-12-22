package org.realscale.neoforge;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

/** Explicit marker for the preview's linear preliminary surface density.
 * Numerically retains the original (heightSignal + Y gradient) + 0.390625.
 * A foreign/nonlinear height input can still compute normally but cannot
 * use the analytic scan shortcut. */
public final class GeoMorphPreliminaryDensity implements DensityFunction.SimpleFunction {
    public static final double THRESHOLD=.390625;
    private static final DensityFunction GRADIENT=DensityFunctions.yClampedGradient(
            GeoMorphMetric.MIN_Y,GeoMorphMetric.MAX_Y+1,
            (GeoMorphMetric.SEA_Y-GeoMorphMetric.MIN_Y)/128.0,
            (GeoMorphMetric.SEA_Y-(GeoMorphMetric.MAX_Y+1))/128.0);
    private final DensityFunction heightSignal;
    public GeoMorphPreliminaryDensity(DensityFunction heightSignal){this.heightSignal=heightSignal;}
    public static final MapCodec<GeoMorphPreliminaryDensity> MAP_CODEC=
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("height_signal")
                    .xmap(GeoMorphPreliminaryDensity::new,d->d.heightSignal);
    private static final KeyDispatchDataCodec<GeoMorphPreliminaryDensity> DISPATCH=KeyDispatchDataCodec.of(MAP_CODEC);
    public static DensityFunction unwrap(DensityFunction f){
        for(int i=0;i<8&&f instanceof DensityFunctions.HolderHolder h;i++)f=h.function().value();
        return f;
    }
    public DensityFunction heightSignal(){return heightSignal;}
    public boolean usesHeight(DensityFunction expected){return unwrap(heightSignal)==unwrap(expected);}
    @Override public double compute(DensityFunction.FunctionContext ctx){
        return (heightSignal.compute(ctx)+GRADIENT.compute(ctx))+THRESHOLD;
    }
    @Override public DensityFunction mapAll(DensityFunction.Visitor visitor){
        DensityFunction h=heightSignal.mapAll(visitor);
        return visitor.apply(h==heightSignal?this:new GeoMorphPreliminaryDensity(h));
    }
    @Override public double minValue(){return heightSignal.minValue()+GRADIENT.minValue()+THRESHOLD;}
    @Override public double maxValue(){return heightSignal.maxValue()+GRADIENT.maxValue()+THRESHOLD;}
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec(){return DISPATCH;}
    public int trySurface(int x,int z,int minY,int height,int step){
        if(!(unwrap(heightSignal) instanceof GeoMorphMetricDensity)
                ||minY!=GeoMorphMetric.MIN_Y||height!=GeoMorphMetric.MAX_Y+1-minY)
            return Integer.MIN_VALUE;
        double h=GeoMorphMetric.SEA_Y+128.0*heightSignal.compute(
                new DensityFunction.SinglePointContext(x,GeoMorphMetric.SEA_Y,z));
        return GeoMorphSurfaceScan.find(h,minY,height,step,
                y->compute(new DensityFunction.SinglePointContext(x,y,z)));
    }
}

