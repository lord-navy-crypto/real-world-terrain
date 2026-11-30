package org.realscale.neoforge.compat.lostcities.mixin;

import org.objectweb.asm.Opcodes;
import org.realscale.neoforge.compat.lostcities.LostCitiesTerrainAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lost Cities' bridge generator reads profile.GROUNDLEVEL directly instead of
 * using BuildingInfo. Scope those reads to the current chunk's anchored city
 * ground so bridges and their edge connections follow the same local datum.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.gen.Bridges", remap = false)
public abstract class BridgesGroundAnchorMixin {
    @Inject(method = "generateBridge", at = @At("HEAD"), require = 0, remap = false)
    private static void realscale$beginBridge(
            @Coerce Object feature,
            @Coerce Object info,
            @Coerce Object bridgePart,
            @Coerce Object orientation,
            CallbackInfo callbackInfo
    ) {
        LostCitiesTerrainAnchor.beginBridge(info);
    }

    @Redirect(
            method = "generateBridge",
            at = @At(
                    value = "FIELD",
                    target = "Lmcjty/lostcities/config/LostCityProfile;GROUNDLEVEL:I",
                    opcode = Opcodes.GETFIELD
            ),
            require = 0,
            allow = 5,
            remap = false
    )
    private static int realscale$useAnchoredBridgeGround(@Coerce Object profile) {
        return LostCitiesTerrainAnchor.bridgeGroundLevel(profile);
    }

    @Redirect(
            method = "generateBridge",
            at = @At(
                    value = "FIELD",
                    target = "Lmcjty/lostcities/worldgen/lost/BuildingInfo;groundLevel:I",
                    opcode = Opcodes.GETFIELD
            ),
            require = 0,
            allow = 1,
            remap = false
    )
    private static int realscale$extendBridgeSupportToCityGround(@Coerce Object info) {
        return LostCitiesTerrainAnchor.bridgeSupportGroundLevel(info);
    }

    @Inject(method = "generateBridge", at = @At("RETURN"), require = 0, remap = false)
    private static void realscale$endBridge(CallbackInfo callbackInfo) {
        LostCitiesTerrainAnchor.endBridge();
    }
}
