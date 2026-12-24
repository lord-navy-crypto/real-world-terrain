package org.realscale.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Legacy cave topology in sea-relative coordinates, with local mountain-depth guards. */
public record ExtendedTerrainCaverns(DensityFunction base,
        DensityFunction smallCaves, DensityFunction warp, java.util.Optional<DensityFunction> geology) implements DensityFunction.SimpleFunction {
    public ExtendedTerrainCaverns(DensityFunction base,DensityFunction smallCaves,DensityFunction warp){this(base,smallCaves,warp,java.util.Optional.empty());}
    public static final MapCodec<ExtendedTerrainCaverns> MAP_CODEC =
        RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("base").forGetter(ExtendedTerrainCaverns::base),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("small_caves").forGetter(ExtendedTerrainCaverns::smallCaves),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("warp").forGetter(ExtendedTerrainCaverns::warp),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("geology").forGetter(ExtendedTerrainCaverns::geology)
        ).apply(i, ExtendedTerrainCaverns::new));
    private static final KeyDispatchDataCodec<ExtendedTerrainCaverns> DISPATCH =
        KeyDispatchDataCodec.of(MAP_CODEC);

    @Override public double compute(DensityFunction.FunctionContext ctx) {
        if(!DensityPerfSampler.ENABLED)return computeUnprofiled(ctx);
        long start=DensityPerfSampler.begin(DensityPerfSampler.Stage.EXTENDED_CAVE);
        try{return computeUnprofiled(ctx);}
        finally{DensityPerfSampler.finish(DensityPerfSampler.Stage.EXTENDED_CAVE,start);}
    }
    private double computeUnprofiled(DensityFunction.FunctionContext ctx) {
        double original=base.compute(ctx);
        int physicalY=ctx.blockY();
        if(physicalY<ExtendedVerticalMath.MIN_Y+ExtendedVerticalMath.CAVE_BOTTOM_MARGIN || original<=0.0)
            return original;
        double regional=GeoMorphGeology37.carve(geology,ctx,original);
        if(regional<0)return regional;
        double canonical=ExtendedVerticalMath.canonicalCaveY(physicalY);
        int y=ExtendedVerticalMath.canonicalCaveFloor(canonical);
        if(y<GrandOverworldCaveNetwork.MIN_Y)
            return original;
        int x=ctx.blockX(),z=ctx.blockZ();
        double entrance=y>=110 && y<=GrandOverworldCaveNetwork.MAX_Y
                ?GrandOverworldCaveNetwork.entranceStrength(x,y,z):0;
        if(!ExtendedVerticalMath.buried(original))
            return entrance>0?Math.min(original,-2.0*entrance):original;
        long mask=y>GrandOverworldCaveNetwork.MAX_GEOMETRY_Y+2
                ?0L:GrandOverworldCaveNetwork.componentMaskForColumnAtHeight(x,y,z);
        int extraMask=(y<GrandOverworldCaveDesignV2.MIN_EXTRA_Y-2
                ||y>GrandOverworldCaveDesignV2.MAX_EXTRA_Y+2)
                ?0:GrandOverworldCaveDesignV2.componentMaskForColumn(x,z);
        boolean extra=extraMask!=0 && GrandOverworldCaveDesignV2.mayTouchColumn(x,y,z,extraMask);
        if(mask==0L && !extra) {
            double chosen=RealScaleDomainComposition.compose(original,smallCaves.compute(ctx),0);
            return Math.min(chosen,entrance>0?-2.0*entrance:original);
        }
        double shift=Math.max(-1.0,Math.min(1.0,warp.compute(ctx)));
        double wx=x+shift*6.0,wy=canonical+shift*2.0,wz=z-shift*5.0;
        double existing=mask!=0L
                ?GrandOverworldCaveNetwork.strengthFromColumnWithMask(
                        x,z,wx,wy,wz,mask):0;
        double addition=extra?GrandOverworldCaveDesignV2.strengthFromColumn(
                x,z,wx,wy,wz,extraMask):0;
        double strength=Math.max(existing,addition);
        double giantVoid=strength>0?-2.4*strength:original;
        double chosen=(strength>0 && giantVoid<=smallCaves.minValue())
                ?giantVoid:RealScaleDomainComposition.compose(original,smallCaves.compute(ctx),strength);
        return Math.min(chosen,entrance>0?-2.0*entrance:original);
    }

    @Override public DensityFunction mapAll(DensityFunction.Visitor visitor) {
        return visitor.apply(new ExtendedTerrainCaverns(base.mapAll(visitor),
            smallCaves.mapAll(visitor),warp.mapAll(visitor),geology.map(g->g.mapAll(visitor))));
    }
    @Override public double minValue() {
        return Math.min(-3.0,Math.min(base.minValue(),smallCaves.minValue()));
    }
    @Override public double maxValue() { return base.maxValue(); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return DISPATCH; }
}

