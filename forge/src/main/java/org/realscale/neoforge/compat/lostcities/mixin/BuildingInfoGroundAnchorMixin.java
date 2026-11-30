package org.realscale.neoforge.compat.lostcities.mixin;

import org.objectweb.asm.Opcodes;
import org.realscale.neoforge.compat.lostcities.LostCitiesTerrainAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional bridge for Lost Cities 1.20.x.
 *
 * Injects after BuildingInfo assigns the profile's fixed water/ground datum,
 * but before it calculates building floors and cellar limits. The target is
 * pseudo so RealScale remains safe when Lost Cities is not installed.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.lost.BuildingInfo", remap = false)
public abstract class BuildingInfoGroundAnchorMixin {
    @Inject(
            method = "<init>",
            at = @At(
                    value = "FIELD",
                    target = "Lmcjty/lostcities/worldgen/lost/BuildingInfo;waterLevel:I",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            ),
            require = 0,
            remap = false
    )
    private void realscale$anchorGroundToTerrain(CallbackInfo callbackInfo) {
        LostCitiesTerrainAnchor.apply(this);
    }
}
