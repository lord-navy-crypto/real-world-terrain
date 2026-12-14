package org.realscale.neoforge.mixin;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.realscale.neoforge.ExtendedPreliminaryDensity;
import org.realscale.neoforge.ExtendedSkyCellAquifer;
import org.realscale.neoforge.ExtendedSkyCellMath;
import org.realscale.neoforge.ExtendedVerticalMath;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Classifies one native filled noise cell once, rather than re-entering
 * material/pressure selection for every guaranteed-air block. No sections
 * are left unfinished, and actual density includes modded structure effects.
 */
@Mixin(NoiseChunk.class)
public abstract class ExtendedSkyCellMixin {
    @Unique private static final boolean REALSCALE$CELL_FAST =
            Boolean.getBoolean("realscale.extended.skyCellFastPath")
            && !Boolean.getBoolean("realscale.extended.referenceNoise");
    @Shadow @Final private Aquifer aquifer;
    @Shadow @Final private DensityFunction initialDensityNoJaggedness;
    @Shadow @Final private NoiseSettings noiseSettings;
    @Shadow @Final private int cellWidth;
    @Shadow @Final private int cellHeight;
    @Shadow private int cellStartBlockX;
    @Shadow private int cellStartBlockY;
    @Shadow private int cellStartBlockZ;
    @Shadow private boolean interpolating;
    @Shadow private int inCellX;
    @Shadow private int inCellY;
    @Shadow private int inCellZ;
    @Unique private static final java.util.concurrent.atomic.AtomicBoolean REALSCALE$FIRST_AIR =
            new java.util.concurrent.atomic.AtomicBoolean();
    @Unique private double[] realscale$materialValues;
    @Unique private boolean realscale$airCell;

    // Minecraft 1.21.1 constructor has exactly ONE DensityFunction.mapAll
    // call: cacheAllInCell(finalDensity + BeardifierMarker). NoiseRouter's
    // separate mapAll call has a different owner. Do not guess cache order.
    @Redirect(method="<init>",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    private DensityFunction realscale$captureMaterialCache(DensityFunction function,
            DensityFunction.Visitor visitor) {
        DensityFunction actual=function.mapAll(visitor);
        if (REALSCALE$CELL_FAST && actual instanceof ExtendedCellDensityAccessor access)
            realscale$materialValues=access.realscale$cellValues();
        return actual;
    }

    @Inject(method="selectCellYZ",at=@At("RETURN"))
    private void realscale$classifyCell(int cellY,int cellZ,CallbackInfo ci) {
        realscale$airCell=false;
        if(!REALSCALE$CELL_FAST || realscale$materialValues==null || !interpolating
                || !(initialDensityNoJaggedness instanceof ExtendedPreliminaryDensity)
                || noiseSettings.minY()!=ExtendedVerticalMath.MIN_Y
                || noiseSettings.height()!=ExtendedVerticalMath.HEIGHT
                || !(aquifer instanceof ExtendedSkyCellAquifer sky)) return;
        // Check the cheap local fluid bound before scanning the already-filled
        // array. Any positive, NaN or infinite result requires native handling.
        if(sky.realscale$allAirFluidCell(cellStartBlockX,cellStartBlockY,
                cellStartBlockZ,cellWidth,cellHeight)
                && ExtendedSkyCellMath.allNonPositive(realscale$materialValues,cellWidth,cellHeight)) {
            realscale$airCell=true;
            if (!REALSCALE$FIRST_AIR.get() && REALSCALE$FIRST_AIR.compareAndSet(false,true))
                System.err.println("REALSCALE_EXTENDED_SKY_CELL_CLASSIFIED");
        }
    }

    @Inject(method="getInterpolatedState",at=@At("HEAD"),cancellable=true)
    private void realscale$airMaterial(CallbackInfoReturnable<BlockState> cir) {
        if(realscale$airCell && interpolating
                && inCellX>=0 && inCellX<cellWidth
                && inCellY>=0 && inCellY<cellHeight
                && inCellZ>=0 && inCellZ<cellWidth) {
            ((ExtendedSkyCellAquifer)aquifer).realscale$clearFluidUpdate();
            cir.setReturnValue(Blocks.AIR.defaultBlockState());
        }
    }

    @Inject(method={"initializeForFirstCellX","advanceCellX","swapSlices","stopInterpolation"},at=@At("HEAD"))
    private void realscale$resetCell(CallbackInfo ci) {
        realscale$airCell=false;
    }
}
