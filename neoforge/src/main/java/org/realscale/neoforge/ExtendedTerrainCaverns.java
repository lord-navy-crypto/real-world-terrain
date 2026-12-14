package org.realscale.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Dedicated deep cave graph. Legacy cave codecs and saved noise IDs stay unchanged. */
public record ExtendedTerrainCaverns(DensityFunction base, DensityFunction upperCaves,
        DensityFunction smallCaves, DensityFunction warp) implements DensityFunction.SimpleFunction {
    public static final MapCodec<ExtendedTerrainCaverns> MAP_CODEC =
        RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("base").forGetter(ExtendedTerrainCaverns::base),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("upper_caves").forGetter(ExtendedTerrainCaverns::upperCaves),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("small_caves").forGetter(ExtendedTerrainCaverns::smallCaves),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("warp").forGetter(ExtendedTerrainCaverns::warp)
        ).apply(i, ExtendedTerrainCaverns::new));
    private static final KeyDispatchDataCodec<ExtendedTerrainCaverns> DISPATCH =
        KeyDispatchDataCodec.of(MAP_CODEC);

    @Override public double compute(DensityFunction.FunctionContext ctx) {
        final int y = ctx.blockY();
        // The proven upper network retains its rare, intentionally open entrances.
        // Its 0.24 density roof guard equals ~31 blocks in this linear graph.
        if (y >= GrandOverworldCaveNetwork.MIN_Y && y <= GrandOverworldCaveNetwork.MAX_Y)
            return upperCaves.compute(ctx);
        final double original = base.compute(ctx);
        if (!ExtendedVerticalMath.safeCave(y, original)) return original;

        // In the deep domain reuse the deterministic connected hall topology,
        // translated in X/Z and Y so upper and lower corridors are not copies
        // directly underneath each other. Cull columns before any 3D evaluation.
        double strength = 0;
        if (ExtendedVerticalMath.deepGalleryCandidate(y)) {
            int x = ctx.blockX() + 8192, z = ctx.blockZ() - 8192;
            long mask = GrandOverworldCaveNetwork.componentMaskForColumn(x,z);
            if (mask != 0L) {
                double shift = Math.max(-1, Math.min(1, warp.compute(ctx)));
                strength = GrandOverworldCaveNetwork.strengthFromColumnWithMask(
                    x,z,x+shift*6.0,y+ExtendedVerticalMath.DEEP_NETWORK_OFFSET+shift*2.0,
                    z-shift*5.0,mask);
            }
        }
        double giantVoid = strength > 0 ? -2.4 * strength : original;
        if (strength > 0 && giantVoid <= smallCaves.minValue()) return giantVoid;
        return RealScaleDomainComposition.compose(original, smallCaves.compute(ctx), strength);
    }

    @Override public DensityFunction mapAll(DensityFunction.Visitor visitor) {
        return visitor.apply(new ExtendedTerrainCaverns(base.mapAll(visitor),upperCaves.mapAll(visitor),
            smallCaves.mapAll(visitor),warp.mapAll(visitor)));
    }
    @Override public double minValue() {
        return Math.min(-3.0, Math.min(upperCaves.minValue(), Math.min(base.minValue(),smallCaves.minValue())));
    }
    @Override public double maxValue() { return Math.max(base.maxValue(), upperCaves.maxValue()); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return DISPATCH; }
}
