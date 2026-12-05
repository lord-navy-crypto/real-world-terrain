package org.realscale.neoforge.compat.lostcities.mixin;

import org.objectweb.asm.Opcodes;
import org.realscale.neoforge.compat.lostcities.LostCitiesTerrainAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Optional bridge for Lost Cities 1.20.x.
 *
 * Redirects BuildingInfo's groundLevel assignment after provider, coord,
 * multiBuildingPos and cityLevel have been initialized. This avoids injecting
 * into a constructor at a field-write injection point, which Mixin rejects.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.lost.BuildingInfo", remap = false)
public abstract class BuildingInfoGroundAnchorMixin {
    @Redirect(
            method = "<init>",
            at = @At(
                    value = "FIELD",
                    target = "Lmcjty/lostcities/worldgen/lost/BuildingInfo;groundLevel:I",
                    opcode = Opcodes.PUTFIELD
            ),
            require = 1,
            remap = false
    )
    private void realscale$redirectGroundLevel(
            @Coerce Object buildingInfo,
            int originalGroundLevel
    ) {
        LostCitiesTerrainAnchor.setGroundLevel(buildingInfo, originalGroundLevel);
    }
}
