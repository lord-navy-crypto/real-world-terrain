package org.realscale.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Opt-in codec: explicitly metre-native height signal. Not wired into any
 * existing world preset. All input functions must be Y invariant and callable
 * with SinglePointContext, as enforced by the experimental exporter. */
public final class GeoMorphMetricDensity implements DensityFunction.SimpleFunction {
    private final DensityFunction continent,relief,temperature,humidity,geology;
    private volatile GeoMorphMetric.Engine engine;
    private final ThreadLocal<MeasuredColumnMemo> memo=ThreadLocal.withInitial(MeasuredColumnMemo::new);
    public GeoMorphMetricDensity(DensityFunction continent,DensityFunction relief,DensityFunction temperature,DensityFunction humidity,DensityFunction geology){
        this.continent=continent;this.relief=relief;this.temperature=temperature;this.humidity=humidity;this.geology=geology;
    }
    public static final MapCodec<GeoMorphMetricDensity> MAP_CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("continent").forGetter(d->d.continent),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("relief").forGetter(d->d.relief),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("temperature").forGetter(d->d.temperature),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("humidity").forGetter(d->d.humidity),
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("geology").forGetter(d->d.geology)
    ).apply(i,GeoMorphMetricDensity::new));
    private static final KeyDispatchDataCodec<GeoMorphMetricDensity> DISPATCH=KeyDispatchDataCodec.of(MAP_CODEC);
    private GeoMorphMetric.Context at(int x,int z){
        var c=new DensityFunction.SinglePointContext(x,0,z);
        return new GeoMorphMetric.Context(continent.compute(c),relief.compute(c),temperature.compute(c),humidity.compute(c),geology.compute(c));
    }
    private GeoMorphMetric.Engine engine(){
        var e=engine;
        if(e==null)synchronized(this){
            e=engine;
            if(e==null){
                long seed=Double.doubleToLongBits(at(1793,-2489).geology())^Long.rotateLeft(Double.doubleToLongBits(at(-7301,1091).geology()),17);
                engine=e=new GeoMorphMetric.Engine(seed,this::at);
            }
        }
        return e;
    }
    @Override public double compute(DensityFunction.FunctionContext ctx){
        int x=ctx.blockX(),z=ctx.blockZ();
        MeasuredColumnMemo m=memo.get();
        if(m.lookup(x,z))return m.value();
        // The existing gradient is (63-y)/128; this signal is (height-63)/128.
        double value=(engine().height(x,z,at(x,z))-GeoMorphMetric.SEA_Y)/128.0;
        m.store(value);return value;
    }
    @Override public DensityFunction mapAll(DensityFunction.Visitor visitor){
        return visitor.apply(new GeoMorphMetricDensity(continent.mapAll(visitor),relief.mapAll(visitor),temperature.mapAll(visitor),humidity.mapAll(visitor),geology.mapAll(visitor)));
    }
    @Override public double minValue(){return (GeoMorphMetric.MIN_Y-GeoMorphMetric.SEA_Y)/128.0;}
    @Override public double maxValue(){return (GeoMorphMetric.MAX_Y-GeoMorphMetric.SEA_Y)/128.0;}
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec(){return DISPATCH;}
}
