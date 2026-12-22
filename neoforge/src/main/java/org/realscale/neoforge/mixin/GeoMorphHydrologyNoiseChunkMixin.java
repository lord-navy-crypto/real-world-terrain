package org.realscale.neoforge.mixin;

import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.realscale.neoforge.*;
import org.spongepowered.asm.mixin.*;

@Mixin(NoiseChunk.class)
public abstract class GeoMorphHydrologyNoiseChunkMixin implements GeoMorphHydrologyAccess29 {
    @Unique private static final java.util.concurrent.atomic.AtomicBoolean REALSCALE$AUDIT29=new java.util.concurrent.atomic.AtomicBoolean();
    @Unique private GeoMorphMetricDensity realscale$hydro29;
    @Unique private long[] realscale$tags29,realscale$bands29;
    @Unique private boolean[] realscale$valid29;
    @Inject(method="<init>",at=@At("RETURN"))
    private void realscale$readSeededHydrology29(int cells,RandomState randomState,int startX,int startZ,
            NoiseSettings noiseSettings,DensityFunctions.BeardifierOrMarker beardifier,
            NoiseGeneratorSettings settings,Aquifer.FluidPicker picker,Blender blender,CallbackInfo ci){
        // Use the already seeded world-level graph, not NoiseChunk cache
        // wrappers. Every chunk of this RandomState shares the immutable plan.
        DensityFunction f=GeoMorphPreliminaryDensity.unwrap(randomState.router().initialDensityWithoutJaggedness());
        String outer=f.getClass().getName();
        if(f instanceof ExtendedPreliminaryDensity p)f=p.heightSignal();
        else if(f instanceof GeoMorphPreliminaryDensity p)f=p.heightSignal();
        f=GeoMorphPreliminaryDensity.unwrap(f);
        if(f instanceof GeoMorphMetricDensity m&&m.hydrologyEnabled())realscale$hydro29=m;
        if(Boolean.getBoolean("realscale.hydrology.audit")&&REALSCALE$AUDIT29.compareAndSet(false,true)){
            System.err.println("REALSCALE_HYDRO_BIND29 outer="+outer+" inner="+f.getClass().getName()+" active="+(realscale$hydro29!=null));
            if(realscale$hydro29!=null)realscale$hydro29.auditTargets(startX,startZ);
        }
    }
    @Override public boolean realscale$hasHydrology29(){return realscale$hydro29!=null;}
    @Override public long realscale$riverBand29(int x,int z){
        if(!realscale$hasHydrology29())return 0;
        if(realscale$tags29==null){
            realscale$tags29=new long[256];realscale$bands29=new long[256];realscale$valid29=new boolean[256];
        }
        int i=((z&15)<<4)|(x&15);long tag=((long)x<<32)|(z&0xffffffffL);
        if(!realscale$valid29[i]||realscale$tags29[i]!=tag){
            realscale$bands29[i]=realscale$hydro29.riverBand(x,z);
            realscale$tags29[i]=tag;realscale$valid29[i]=true;
        }
        return realscale$bands29[i];
    }
}
