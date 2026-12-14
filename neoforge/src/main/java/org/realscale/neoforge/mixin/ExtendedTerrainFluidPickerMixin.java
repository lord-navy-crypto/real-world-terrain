package org.realscale.neoforge.mixin;

import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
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
        if (!settings.unwrapKey().map(k -> k.location().toString().equals("realscale:extended_terrain"))
                .orElse(false)) return;
        var noise = settings.value().noiseSettings();
        if (noise.minY() != ExtendedVerticalMath.MIN_Y || noise.height() != ExtendedVerticalMath.HEIGHT)
            return;
        // Vanilla normally assumes lava below roughly Y=-54. That policy
        // would render almost all 1968 new layers inaccessible. Keep the
        // normal sea-level fluid above the deep zone and the global lava
        // table near bedrock; local aquifer noise remains enabled.
        Aquifer.FluidStatus lava = new Aquifer.FluidStatus(ExtendedVerticalMath.DEEP_LAVA_LEVEL,
                Blocks.LAVA.defaultBlockState());
        Aquifer.FluidStatus dry = new Aquifer.FluidStatus(ExtendedVerticalMath.DEEP_LAVA_LEVEL,
                Blocks.AIR.defaultBlockState());
        Aquifer.FluidStatus ocean = new Aquifer.FluidStatus(settings.value().seaLevel(),
                settings.value().defaultFluid());
        globalFluidPicker = () -> (x,y,z) ->
                y < ExtendedVerticalMath.DEEP_LAVA_LEVEL ? lava :
                ExtendedVerticalMath.deepDry(y) ? dry : ocean;
    }
}
