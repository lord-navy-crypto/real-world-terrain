package org.realscale.neoforge.mixin;

import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.realscale.neoforge.ExtendedTerrainHeightContext;
import org.realscale.neoforge.ExtendedVerticalMath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Interpret standard absolute anchors in legacy coordinates for this preset.
 * Above-bottom and below-top anchors retain their original semantics. */
@Mixin(targets="net.minecraft.world.level.levelgen.VerticalAnchor$Absolute")
public abstract class ExtendedTerrainAbsoluteAnchorMixin {
    @Inject(method="resolveY",at=@At("RETURN"),cancellable=true)
    private void realscale$translateAnchor(WorldGenerationContext context,CallbackInfoReturnable<Integer> cir) {
        if(context instanceof ExtendedTerrainHeightContext ext && ext.realscale$isExtendedTerrain())
            cir.setReturnValue(ExtendedVerticalMath.translateLegacyY(cir.getReturnValue()));
    }
}
