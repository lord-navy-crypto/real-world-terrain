package org.realscale.neoforge.mixin;

import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.BiomeSource;
import org.realscale.neoforge.ExtendedFluidPicker;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.realscale.neoforge.ExtendedVerticalMath;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scoped to the new saved settings ID; never changes other dimensions or presets. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class ExtendedTerrainFluidPickerMixin {
    @Shadow @Final @Mutable private Supplier<Aquifer.FluidPicker> globalFluidPicker;

    @Inject(method="<init>",at=@At("RETURN"))
    private void realscale$extendedFluidPicker(BiomeSource source,
            Holder<NoiseGeneratorSettings> settings, CallbackInfo ci) {
        if (!settings.unwrapKey().map(k -> ExtendedVerticalMath.isSettingsId(k.location().toString()))
                .orElse(false)) return;
        var noise = settings.value().noiseSettings();
        if (noise.minY() != ExtendedVerticalMath.MIN_Y || noise.height() != ExtendedVerticalMath.HEIGHT)
            return;
        // Keep the legacy subsurface water/lava bands relative to the new sea level.
        if (settings.value().seaLevel()!=ExtendedVerticalMath.SEA_LEVEL) return;
        ExtendedFluidPicker picker = new ExtendedFluidPicker(settings.value().defaultFluid());
        globalFluidPicker = () -> picker;
        if(Boolean.getBoolean("realscale.hydrology.audit"))
            System.err.println("REALSCALE_EXTENDED_VERTICAL_GUARD "+settings.unwrapKey().orElseThrow().location()+" sea="+settings.value().seaLevel()+" min="+noise.minY()+" height="+noise.height());
    }
}
