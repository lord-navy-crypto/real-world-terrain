package org.realscale.neoforge.mixin;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.realscale.neoforge.ExtendedTerrainHeightContext;
import org.realscale.neoforge.ExtendedVerticalMath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldGenerationContext.class)
public abstract class ExtendedTerrainHeightContextMixin implements ExtendedTerrainHeightContext {
    @Unique private boolean realscale$extendedTerrain;

    @Inject(method="<init>",at=@At("RETURN"))
    private void realscale$captureSettings(ChunkGenerator generator,LevelHeightAccessor world,CallbackInfo ci) {
        realscale$extendedTerrain=generator instanceof NoiseBasedChunkGenerator noise
            && noise.generatorSettings().unwrapKey()
                .map(key -> "realscale:extended_terrain".equals(key.location().toString())).orElse(false)
            && world.getMinBuildHeight()==ExtendedVerticalMath.MIN_Y
            && world.getHeight()==ExtendedVerticalMath.HEIGHT;
    }
    @Override public boolean realscale$isExtendedTerrain() { return realscale$extendedTerrain; }
}
