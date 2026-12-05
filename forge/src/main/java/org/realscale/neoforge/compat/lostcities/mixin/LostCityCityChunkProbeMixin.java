package org.realscale.neoforge.compat.lostcities.mixin;

import org.realscale.neoforge.compat.lostcities.LostCitiesTerrainAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional CI probe for real Lost Cities city chunks. It is inert unless the
 * test JVM explicitly sets -Drealscale.lostcities.test=true.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.LostCityTerrainFeature", remap = false)
public abstract class LostCityCityChunkProbeMixin {
    @Inject(method = "doCityChunk", at = @At("HEAD"), require = 0, remap = false)
    private void realscale$recordCityChunk(
            @Coerce Object buildingInfo,
            @Coerce Object heightmap,
            @Coerce Object chunk,
            CallbackInfo callbackInfo
    ) {
        LostCitiesTerrainAnchor.recordCityChunk(buildingInfo);
    }
}
