package org.realscale.neoforge.compat.lostcities.mixin;

import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.realscale.neoforge.compat.lostcities.LostCitiesTerrainAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps RealScale as the owner of natural terrain while allowing Lost Cities
 * to place buildings, streets, bridges, and city decoration on the generated
 * Overworld. All redirects are scoped to LostCityTerrainFeature methods and
 * fall back to the original implementation outside RealScale or when the
 * server-side structure-only setting is disabled.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.worldgen.LostCityTerrainFeature", remap = false)
public abstract class LostCityTerrainPreservationMixin {
    @Shadow(remap = false)
    private int moveDown(int x, int z, int height, int maxBuildLimit) {
        throw new AssertionError("Lost Cities shadow method was not transformed");
    }

    @Shadow(remap = false)
    private int moveUp(int x, int z, int height, boolean doWater) {
        throw new AssertionError("Lost Cities shadow method was not transformed");
    }

    @Inject(method = "doCityChunk", at = @At("HEAD"), require = 1, remap = false)
    private void realscale$beginStructureOnlyCityChunk(
            @Coerce Object buildingInfo,
            @Coerce Object heightmap,
            @Coerce Object chunk,
            CallbackInfo callbackInfo
    ) {
        LostCitiesTerrainAnchor.beginStructureOnlyCityChunk(buildingInfo);
    }

    @Inject(method = "doCityChunk", at = @At("RETURN"), require = 1, remap = false)
    private void realscale$endStructureOnlyCityChunk(
            @Coerce Object buildingInfo,
            @Coerce Object heightmap,
            @Coerce Object chunk,
            CallbackInfo callbackInfo
    ) {
        LostCitiesTerrainAnchor.endStructureOnlyCityChunk();
    }

    @Redirect(
            method = "doCityChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lmcjty/lostcities/worldgen/LostCityTerrainFeature;moveDown(IIII)I"
            ),
            require = 1,
            remap = false
    )
    private int realscale$preserveNaturalTerrainDuringMoveDown(
            @Coerce Object feature,
            int x,
            int z,
            int height,
            int maxBuildLimit
    ) {
        if (LostCitiesTerrainAnchor.skipCitySurfaceLeveling()) {
            // A non-sentinel result prevents Lost Cities from calling moveUp.
            return 0;
        }
        return moveDown(x, z, height, maxBuildLimit);
    }

    @Redirect(
            method = "doCityChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lmcjty/lostcities/worldgen/LostCityTerrainFeature;moveUp(IIIZ)I"
            ),
            require = 1,
            remap = false
    )
    private int realscale$preserveNaturalTerrainDuringMoveUp(
            @Coerce Object feature,
            int x,
            int z,
            int height,
            boolean doWater
    ) {
        if (LostCitiesTerrainAnchor.skipCitySurfaceLeveling()) {
            return 0;
        }
        return moveUp(x, z, height, doWater);
    }

    @Redirect(
            method = "doCityChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lmcjty/lostcities/worldgen/ChunkDriver;setBlockRange(IIIILnet/minecraft/world/level/block/state/BlockState;)V",
                    ordinal = 0
            ),
            require = 1,
            remap = false
    )
    private void realscale$preserveNaturalBedrock(
            @Coerce Object driver,
            int x,
            int y,
            int z,
            int y2,
            BlockState state
    ) {
        LostCitiesTerrainAnchor.setBlockRangeForCityChunk(this, driver, x, y, z, y2, state);
    }

    @Redirect(
            method = "doCityChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lmcjty/lostcities/worldgen/ChunkDriver;setBlockRange(IIIILnet/minecraft/world/level/block/state/BlockState;)V",
                    ordinal = 1
            ),
            require = 1,
            remap = false
    )
    private void realscale$preserveNaturalHighWater(
            @Coerce Object driver,
            int x,
            int y,
            int z,
            int y2,
            BlockState state
    ) {
        LostCitiesTerrainAnchor.setBlockRangeForCityChunk(this, driver, x, y, z, y2, state);
    }

    @Redirect(
            method = "doNormalChunk",
            at = @At(
                    value = "INVOKE",
                    target = "Lmcjty/lostcities/worldgen/LostCityTerrainFeature;correctTerrainShape(Lnet/minecraft/world/level/WorldGenLevel;Lmcjty/lostcities/varia/ChunkCoord;Lmcjty/lostcities/worldgen/ChunkHeightmap;)V"
            ),
            require = 1,
            remap = false
    )
    private void realscale$skipOutsideTerrainShaping(
            @Coerce Object feature,
            WorldGenLevel level,
            @Coerce Object coord,
            @Coerce Object heightmap
    ) {
        LostCitiesTerrainAnchor.correctTerrainShapeIfAllowed(feature, level, coord, heightmap);
    }
}
