package org.realscale.neoforge.mixin;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.realscale.neoforge.*;
import org.spongepowered.asm.mixin.*;

@Mixin(NoiseChunk.class)
public abstract class GeoMorphHydrologyNoiseChunkMixin implements GeoMorphHydrologyAccess29 {
    @Shadow @Final private DensityFunction initialDensityNoJaggedness;
    @Unique private boolean realscale$hydroChecked29;
    @Unique private GeoMorphMetricDensity realscale$hydro29;
    @Unique private long[] realscale$tags29,realscale$bands29;
    @Unique private boolean[] realscale$valid29;
    @Override public boolean realscale$hasHydrology29(){
        if(!realscale$hydroChecked29){
            realscale$hydroChecked29=true;
            DensityFunction f=GeoMorphPreliminaryDensity.unwrap(initialDensityNoJaggedness);
            if(f instanceof ExtendedPreliminaryDensity p)f=p.heightSignal();
            else if(f instanceof GeoMorphPreliminaryDensity p)f=p.heightSignal();
            f=GeoMorphPreliminaryDensity.unwrap(f);
            if(f instanceof GeoMorphMetricDensity m&&m.hydrologyEnabled())realscale$hydro29=m;
        }
        return realscale$hydro29!=null;
    }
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
