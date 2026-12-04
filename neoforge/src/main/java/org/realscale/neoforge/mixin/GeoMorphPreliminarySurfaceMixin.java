package org.realscale.neoforge.mixin;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.realscale.neoforge.GeoMorphPreliminaryDensity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skips the vanilla top-down Y scan only for the explicit linear preview
 * density codec. Other generators and unsupported bounds use vanilla. */
@Mixin(value=NoiseChunk.class,remap=false)
public abstract class GeoMorphPreliminarySurfaceMixin {
    @Shadow @Final private DensityFunction initialDensityNoJaggedness;
    @Shadow @Final private NoiseSettings noiseSettings;
    @Unique private static final AtomicInteger REALSCALE$SCAN_REPORTS=new AtomicInteger();
    @Unique private static final AtomicInteger REALSCALE$DISABLED_REPORTS=new AtomicInteger();
    @Unique private static final boolean REALSCALE$ANALYTIC_ENABLED=
            !Boolean.getBoolean("realscale.experimental.geomorph.disableAnalyticSurface");
    @Inject(method="computePreliminarySurfaceLevel",at=@At("HEAD"),cancellable=true,remap=false)
    private void realscale$analyticSurface(long packed,CallbackInfoReturnable<Integer> cir){
        if(!REALSCALE$ANALYTIC_ENABLED){
            if(REALSCALE$DISABLED_REPORTS.getAndIncrement()==0)
                System.err.println("REALSCALE_GEOMORPH_ANALYTIC_SURFACE_DISABLED");
            return;
        }
        if(!(GeoMorphPreliminaryDensity.unwrap(initialDensityNoJaggedness)
                instanceof GeoMorphPreliminaryDensity linear))return;
        int result=linear.trySurface(ColumnPos.getX(packed),ColumnPos.getZ(packed),
                noiseSettings.minY(),noiseSettings.height(),noiseSettings.getCellHeight());
        if(result==Integer.MIN_VALUE)return;
        if(REALSCALE$SCAN_REPORTS.getAndIncrement()<8)
            System.err.println("REALSCALE_GEOMORPH_ANALYTIC_SURFACE y="+result);
        cir.setReturnValue(result);
    }
}
