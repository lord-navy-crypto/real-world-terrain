package org.realscale.neoforge.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.realscale.neoforge.ExtendedFluidPicker;
import org.realscale.neoforge.ExtendedSkyMath;
import org.realscale.neoforge.ExtendedSkyCellAquifer;
import org.realscale.neoforge.ExtendedSkyCellMath;
import org.realscale.neoforge.ExtendedVerticalMath;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.21.1 exact open-sky fluid shortcut. Never skip positive final density,
 * near-ground pressure checks, cave aquifers, structures, or foreign fluid pickers. */
@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class ExtendedSkyAquiferMixin implements ExtendedSkyCellAquifer {
    @Unique private static final boolean REALSCALE$REFERENCE=Boolean.getBoolean("realscale.extended.referenceNoise");
    @Shadow @Final private NoiseChunk noiseChunk;
    @Shadow @Final private Aquifer.FluidPicker globalFluidPicker;
    @Shadow protected boolean shouldScheduleFluidUpdate;
    @Unique private long[] realscale$skyKeys;
    @Unique private int[] realscale$skyMax;
    @Unique private boolean[] realscale$skyUsed;

    @Inject(method="computeSubstance",at=@At("HEAD"),cancellable=true)
    private void realscale$openSky(DensityFunction.FunctionContext ctx,double density,CallbackInfoReturnable<BlockState> cir) {
        if (REALSCALE$REFERENCE || !(globalFluidPicker instanceof ExtendedFluidPicker) || !(density<=0.0) || !Double.isFinite(density)) return;
        int y=ctx.blockY();
        if (ExtendedSkyMath.minCenterY(y)<=ExtendedVerticalMath.SEA_LEVEL
                || ExtendedSkyMath.maxCenterY(y)>2047) return;
        int gx=ExtendedSkyMath.aquiferGridXZ(ctx.blockX()),gz=ExtendedSkyMath.aquiferGridXZ(ctx.blockZ());
        int max=realscale$maxCenterSurface(gx,gz);
        if (!ExtendedSkyMath.skyAquiferSafe(y,max)) return;
        // All twelve possible center positions satisfy the vanilla first-surface
        // early return, share the fixed sea-level status, and have zero pressure.
        // Vanilla never schedules fluid updates for an AIR block.
        shouldScheduleFluidUpdate=false;
        cir.setReturnValue(Blocks.AIR.defaultBlockState());
    }
    @Override public boolean realscale$allAirFluidCell(int minX,int minY,int minZ,int width,int height) {
        if(REALSCALE$REFERENCE || !(globalFluidPicker instanceof ExtendedFluidPicker)
                || ((Object)noiseChunk instanceof org.realscale.neoforge.GeoMorphHydrologyAccess29 a && a.realscale$hasHydrology29())
                || width<=0 || width>16 || height<=0 || height>16
                || ExtendedSkyMath.minCenterY(minY)<=ExtendedVerticalMath.SEA_LEVEL
                || ExtendedSkyMath.maxCenterY(minY+height-1)>2047) return false;
        int gx0=ExtendedSkyMath.aquiferGridXZ(minX),gx1=ExtendedSkyMath.aquiferGridXZ(minX+width-1);
        int gz0=ExtendedSkyMath.aquiferGridXZ(minZ),gz1=ExtendedSkyMath.aquiferGridXZ(minZ+width-1);
        for(int gx=gx0;gx<=gx1;gx++)for(int gz=gz0;gz<=gz1;gz++)
            if(!ExtendedSkyCellMath.fluidBandSafe(minY,minY+height-1,
                    realscale$maxCenterSurface(gx,gz))) return false;
        return true;
    }
    @Override public void realscale$clearFluidUpdate() { shouldScheduleFluidUpdate=false; }
    @Unique private int realscale$maxCenterSurface(int gx,int gz) {
        if(realscale$skyKeys==null) {
            realscale$skyKeys=new long[4];realscale$skyMax=new int[4];realscale$skyUsed=new boolean[4];
        }
        int slot=((gx&1)<<1)|(gz&1);
        long key=((long)gx<<32)|(gz&0xffffffffL);
        if(realscale$skyUsed[slot] && realscale$skyKeys[slot]==key)return realscale$skyMax[slot];
        int max=Integer.MIN_VALUE;
        for(int x=0;x<6;x++)for(int z=0;z<6;z++)
            max=Math.max(max,noiseChunk.preliminarySurfaceLevel(ExtendedSkyMath.centerQuart(gx,x),ExtendedSkyMath.centerQuart(gz,z)));
        realscale$skyUsed[slot]=true;realscale$skyKeys[slot]=key;realscale$skyMax[slot]=max;
        return max;
    }
}

