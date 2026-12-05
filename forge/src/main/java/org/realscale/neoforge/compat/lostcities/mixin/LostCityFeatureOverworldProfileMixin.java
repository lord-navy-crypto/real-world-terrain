package org.realscale.neoforge.compat.lostcities.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import org.realscale.neoforge.compat.lostcities.LostCitiesOverworldCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Supplies a RealScale-only profile at Lost Cities' profile lookup call site.
 * The original global Config mapping remains untouched for every other world.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.LostCityFeature", remap = false)
public abstract class LostCityFeatureOverworldProfileMixin {
    @Inject(method = "place", at = @At("HEAD"), require = 0, remap = false)
    private void realscale$recordFeaturePlace(
            FeaturePlaceContext<NoneFeatureConfiguration> context,
            CallbackInfoReturnable<Boolean> callbackInfo
    ) {
        LostCitiesOverworldCompat.recordFeaturePlace(context.level());
    }

    @Inject(method = "getOrCreateDimensionInfo", at = @At("HEAD"), require = 0, remap = false)
    private void realscale$beginProfileResolution(
            WorldGenLevel world,
            CallbackInfoReturnable<?> callbackInfo
    ) {
        LostCitiesOverworldCompat.beginProfileResolution(world);
    }

    @Redirect(
            method = "getOrCreateDimensionInfo",
            at = @At(
                    value = "INVOKE",
                    target = "Lmcjty/lostcities/setup/Config;getProfileForDimension(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/String;"
            ),
            require = 0,
            remap = false
    )
    private String realscale$resolveProfileForDimension(ResourceKey<Level> dimension) {
        return LostCitiesOverworldCompat.profileForDimension(dimension);
    }

    @Inject(method = "getOrCreateDimensionInfo", at = @At("RETURN"), require = 0, remap = false)
    private void realscale$endProfileResolution(
            WorldGenLevel world,
            CallbackInfoReturnable<?> callbackInfo
    ) {
        LostCitiesOverworldCompat.endProfileResolution();
    }
}
