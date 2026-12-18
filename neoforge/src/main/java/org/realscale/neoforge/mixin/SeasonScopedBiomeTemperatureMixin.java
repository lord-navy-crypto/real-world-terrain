package org.realscale.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.realscale.neoforge.VerticalEcology;
import org.realscale.neoforge.compat.season.SeasonTemperatureScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Correct the base sample before Serene Seasons applies its own seasonal adjustment. */
@Mixin(Biome.class)
public abstract class SeasonScopedBiomeTemperatureMixin {
    @Inject(method="getTemperature", at=@At("HEAD"), cancellable=true)
    private void realscale$seasonTemperature(BlockPos physical, CallbackInfoReturnable<Float> cir) {
        LevelReader level = SeasonTemperatureScope.current();
        if (level != null) {
            // The original uncached height adjustment is called at the virtual legacy Y.
            // No physical block/biome lookup is moved and no coordinate enters the packed cache.
            cir.setReturnValue(VerticalEcology.temperature((Biome)(Object)this, level, physical));
        }
    }
}
