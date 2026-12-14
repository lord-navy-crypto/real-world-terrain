package org.realscale.neoforge.mixin;

import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.realscale.neoforge.ExtendedPreliminaryDensity;
import org.realscale.neoforge.ExtendedVerticalMath;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseChunk.class)
public abstract class ExtendedPreliminarySurfaceMixin {
    @Unique private static final boolean REALSCALE$REFERENCE=Boolean.getBoolean("realscale.extended.referenceNoise");
    @Shadow @Final private DensityFunction initialDensityNoJaggedness;
    @Shadow @Final private NoiseSettings noiseSettings;
    @Inject(method="computePreliminarySurfaceLevel",at=@At("HEAD"),cancellable=true)
    private void realscale$binarySurface(long column,CallbackInfoReturnable<Integer> cir) {
        if (REALSCALE$REFERENCE || !(initialDensityNoJaggedness instanceof ExtendedPreliminaryDensity density)
            || noiseSettings.minY()!=ExtendedVerticalMath.MIN_Y
            || noiseSettings.height()!=ExtendedVerticalMath.HEIGHT
            || noiseSettings.height()%noiseSettings.getCellHeight()!=0) return;
        cir.setReturnValue(density.preliminaryY(ColumnPos.getX(column),ColumnPos.getZ(column),
            noiseSettings.minY(),noiseSettings.height(),noiseSettings.getCellHeight()));
    }
}
