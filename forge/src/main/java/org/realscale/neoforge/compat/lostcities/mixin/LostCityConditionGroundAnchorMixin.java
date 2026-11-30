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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps Lost Cities loot and spawner floor conditions relative to the anchored
 * BuildingInfo ground in the RealScale Overworld.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.LostCityTerrainFeature", remap = false)
public abstract class LostCityConditionGroundAnchorMixin {
    @Inject(method = "getRandomSpawnerMob", at = @At("HEAD"), require = 0, remap = false)
    private static void realscale$beginSpawnerCondition(
            @Coerce Object level,
            @Coerce Object random,
            @Coerce Object dimensionInfo,
            @Coerce Object buildingInfo,
            @Coerce Object condition,
            @Coerce Object pos,
            CallbackInfoReturnable<?> callbackInfo
    ) {
        LostCitiesTerrainAnchor.beginConditionGround(buildingInfo);
    }

    @Redirect(
            method = "getRandomSpawnerMob",
            at = @At(
                    value = "FIELD",
                    target = "Lmcjty/lostcities/config/LostCityProfile;GROUNDLEVEL:I",
                    opcode = Opcodes.GETFIELD
            ),
            require = 0,
            allow = 1,
            remap = false
    )
    private static int realscale$useLocalSpawnerGround(@Coerce Object profile) {
        return LostCitiesTerrainAnchor.conditionGroundLevel(profile);
    }

    @Inject(method = "getRandomSpawnerMob", at = @At("RETURN"), require = 0, remap = false)
    private static void realscale$endSpawnerCondition(CallbackInfoReturnable<?> callbackInfo) {
        LostCitiesTerrainAnchor.endConditionGround();
    }

    @Inject(method = "createLoot", at = @At("HEAD"), require = 0, remap = false)
    private static void realscale$beginLootCondition(
            @Coerce Object buildingInfo,
            @Coerce Object random,
            @Coerce Object level,
            @Coerce Object pos,
            @Coerce Object condition,
            @Coerce Object dimensionInfo,
            CallbackInfo callbackInfo
    ) {
        LostCitiesTerrainAnchor.beginConditionGround(buildingInfo);
    }

    @Redirect(
            method = "createLoot",
            at = @At(
                    value = "FIELD",
                    target = "Lmcjty/lostcities/config/LostCityProfile;GROUNDLEVEL:I",
                    opcode = Opcodes.GETFIELD
            ),
            require = 0,
            allow = 1,
            remap = false
    )
    private static int realscale$useLocalLootGround(@Coerce Object profile) {
        return LostCitiesTerrainAnchor.conditionGroundLevel(profile);
    }

    @Inject(method = "createLoot", at = @At("RETURN"), require = 0, remap = false)
    private static void realscale$endLootCondition(CallbackInfo callbackInfo) {
        LostCitiesTerrainAnchor.endConditionGround();
    }
}
