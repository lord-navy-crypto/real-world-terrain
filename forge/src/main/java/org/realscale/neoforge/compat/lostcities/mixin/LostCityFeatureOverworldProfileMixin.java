package org.realscale.neoforge.compat.lostcities.mixin;

import net.minecraft.world.level.WorldGenLevel;
import org.realscale.neoforge.compat.lostcities.LostCitiesOverworldCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lazily assigns Lost Cities a profile for the RealScale Overworld before its
 * feature checks whether the current dimension is enabled for city generation.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.LostCityFeature", remap = false)
public abstract class LostCityFeatureOverworldProfileMixin {
    @Inject(
            method = "getDimensionInfo",
            at = @At("HEAD"),
            require = 0,
            remap = false
    )
    private void realscale$enableProfileForOverworld(
            WorldGenLevel world,
            CallbackInfoReturnable<?> callbackInfo
    ) {
        LostCitiesOverworldCompat.ensureOverworldProfile(world);
    }
}
