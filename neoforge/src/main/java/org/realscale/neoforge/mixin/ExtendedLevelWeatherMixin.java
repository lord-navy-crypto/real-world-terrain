package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.realscale.neoforge.VerticalEcology;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Level.class)
public abstract class ExtendedLevelWeatherMixin {
    @Redirect(method="isRainingAt",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation realscale$rain(Biome biome,BlockPos pos) {
        return VerticalEcology.precipitation(biome,(Level)(Object)this,pos);
    }
}
