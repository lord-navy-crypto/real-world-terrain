package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.realscale.neoforge.VerticalEcology;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class ExtendedInitialMobBiomeMixin {
    /** Highest buildable Y is no longer representative of the local surface biome. */
    @Redirect(method="spawnOriginalMobs",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/WorldGenRegion;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
    private Holder<Biome> realscale$surfaceBiome(WorldGenRegion region,BlockPos pos) {
        if (!VerticalEcology.isExtended(region)) return region.getBiome(pos);
        int y=VerticalEcology.solidSurfaceY(region,pos.getX(),pos.getZ(),Heightmap.Types.WORLD_SURFACE_WG);
        y=Math.max(region.getMinBuildHeight(),Math.min(region.getMaxBuildHeight()-1,y+1));
        return region.getBiome(pos.atY(y));
    }
}
