package org.realscale.neoforge.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.realscale.neoforge.GeoMorphHydrologyAccess29;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only fill air-density voxels in the exact modeled surface river band.
 * Never alter solid blocks, cave water below that band or legacy aquifers. */
@Mixin(value=Aquifer.NoiseBasedAquifer.class,priority=1200)
public abstract class GeoMorphHydrologyAquiferMixin {
    @Shadow @Final private NoiseChunk noiseChunk;
    @Shadow protected boolean shouldScheduleFluidUpdate;
    @Unique private static final boolean REALSCALE$AUDIT29=Boolean.getBoolean("realscale.hydrology.audit");
    @Unique private static final java.util.concurrent.atomic.AtomicInteger REALSCALE$AUDIT_COUNT29=new java.util.concurrent.atomic.AtomicInteger();
    @Inject(method="computeSubstance",at=@At("HEAD"),cancellable=true)
    private void realscale$riverWater29(DensityFunction.FunctionContext ctx,double density,CallbackInfoReturnable<BlockState> cir){
        if(!(density<=0)||!Double.isFinite(density)
                ||!((Object)noiseChunk instanceof GeoMorphHydrologyAccess29 access)||!access.realscale$hasHydrology29())return;
        long band=access.realscale$riverBand29(ctx.blockX(),ctx.blockZ());
        int y=ctx.blockY();
        boolean surface=band!=0&&y>=(int)(band>>32)&&y<=(int)band;
        if(!surface&&!access.realscale$groundwater37(ctx.blockX(),y,ctx.blockZ()))return;
        shouldScheduleFluidUpdate=!surface&&access.realscale$dynamicWater41(ctx.blockX(),y,ctx.blockZ());
        cir.setReturnValue(Blocks.WATER.defaultBlockState());
        if(REALSCALE$AUDIT29&&surface&&y<(int)band&&REALSCALE$AUDIT_COUNT29.get()<16
                &&REALSCALE$AUDIT_COUNT29.getAndIncrement()<16)
            System.err.println("REALSCALE_HYDRO_WATER29 "+ctx.blockX()+" "+y+" "+ctx.blockZ());
    }
}
