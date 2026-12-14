package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.realscale.neoforge.VerticalBiomeClimate;
import org.realscale.neoforge.VerticalEcology;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Biome.class)
public abstract class ExtendedBiomeClimateMixin implements VerticalBiomeClimate {
    @Invoker("getHeightAdjustedTemperature")
    public abstract float realscale$temperatureAt(BlockPos pos);

    @Redirect(method="shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
        at=@At(value="INVOKE",target="Lnet/minecraft/world/level/biome/Biome;warmEnoughToRain(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean realscale$freeze(Biome biome,BlockPos pos,LevelReader level,BlockPos physical,boolean edge) {
        return VerticalEcology.warmEnoughToRain(biome,level,pos);
    }
    @Redirect(method="shouldSnow",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/biome/Biome;warmEnoughToRain(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean realscale$snow(Biome biome,BlockPos pos,LevelReader level,BlockPos physical) {
        return VerticalEcology.warmEnoughToRain(biome,level,pos);
    }
}
