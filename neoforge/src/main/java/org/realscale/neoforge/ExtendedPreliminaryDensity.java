package org.realscale.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Monotonic preliminary height contract. Horizontal input is deliberately sampled at Y=0.
 * The original Natural height signal is Y-invariant; explicit contract also keeps custom
 * inputs from invalidating the binary search. Other graphs retain vanilla scanning. */
public record ExtendedPreliminaryDensity(DensityFunction heightSignal,boolean alreadyMapped) implements DensityFunction.SimpleFunction {
    public ExtendedPreliminaryDensity(DensityFunction heightSignal){this(heightSignal,false);}
    private double normalized(double h){return alreadyMapped?h:ExtendedSkyMath.normalizedHeight(h);}
    public static final MapCodec<ExtendedPreliminaryDensity> MAP_CODEC=RecordCodecBuilder.mapCodec(i ->
        i.group(DensityFunction.HOLDER_HELPER_CODEC.fieldOf("height_signal").forGetter(ExtendedPreliminaryDensity::heightSignal),
                Codec.BOOL.optionalFieldOf("already_mapped",false).forGetter(ExtendedPreliminaryDensity::alreadyMapped))
            .apply(i,ExtendedPreliminaryDensity::new));
    private static final KeyDispatchDataCodec<ExtendedPreliminaryDensity> DISPATCH=KeyDispatchDataCodec.of(MAP_CODEC);
    private double altitude(int x,int z) {
        return normalized(heightSignal.compute(new DensityFunction.SinglePointContext(x,0,z)));
    }
    @Override public double compute(DensityFunction.FunctionContext c) {
        return ExtendedSkyMath.preliminary(altitude(c.blockX(),c.blockZ()),c.blockY());
    }
    public int preliminaryY(int x,int z,int min,int height,int step) {
        return ExtendedSkyMath.preliminaryY(altitude(x,z),min,height,step);
    }
    @Override public DensityFunction mapAll(DensityFunction.Visitor visitor) {
        return visitor.apply(new ExtendedPreliminaryDensity(heightSignal.mapAll(visitor),alreadyMapped));
    }
    @Override public double minValue() {return ExtendedSkyMath.preliminary(normalized(heightSignal.minValue()),ExtendedVerticalMath.MAX_Y_EXCLUSIVE);}
    @Override public double maxValue() {return ExtendedSkyMath.preliminary(normalized(heightSignal.maxValue()),ExtendedVerticalMath.MIN_Y);}
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec(){return DISPATCH;}
}


