package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.realscale.neoforge.VerticalBiomeClimate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Biome.class)
public abstract class ExtendedBiomeClimateMixin implements VerticalBiomeClimate {
    @Invoker("getHeightAdjustedTemperature")
    public abstract float realscale$temperatureAt(BlockPos pos);

}
