package org.realscale.neoforge.compat.lostcities.mixin;

import java.util.List;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forces the server's Overworld LevelStem to the built-in RealScale
 * Natural Automate preset before MinecraftServer creates any ServerLevel.
 *
 * Only the Overworld stem is replaced. Existing Nether, End, and other
 * registered dimensions are copied through unchanged.
 */
@Mixin(MinecraftServer.class)
public abstract class ForceNaturalAutomateWorldgenMixin {
    @Unique
    private static final Logger REALSCALE_LOGGER = LogManager.getLogger("RealScale/NaturalAutomate");

    @Unique
    private static final ResourceKey<WorldPreset> NATURAL_AUTOMATE_PRESET =
            ResourceKey.create(
                    Registries.WORLD_PRESET,
                    new ResourceLocation("realscale", "natural_automate_three_realms"));

    @Unique
    private static final String EXPECTED_NOISE_SETTINGS = "realscale:natural_automate_v2";

    @Unique
    private static final String EXPECTED_DIMENSION_TYPE = "realscale:realism_max_overworld";

    @Shadow
    @Final
    @Mutable
    private LayeredRegistryAccess<RegistryLayer> registries;

    @Inject(method = "loadLevel", at = @At("HEAD"))
    private void realscale$forceNaturalAutomateBeforeLevelCreation(CallbackInfo callbackInfo) {
        RegistryAccess.Frozen currentAccess = this.registries.compositeAccess();

        Registry<WorldPreset> presets = currentAccess.registryOrThrow(Registries.WORLD_PRESET);
        WorldPreset preset = presets.get(NATURAL_AUTOMATE_PRESET);
        if (preset == null) {
            throw new IllegalStateException(
                    "RealScale requires world preset " + NATURAL_AUTOMATE_PRESET.location()
                            + ", but it was not loaded. Refusing to start with vanilla terrain.");
        }

        LevelStem naturalAutomateStem = preset.overworld().orElseThrow(() ->
                new IllegalStateException("RealScale Natural Automate preset has no Overworld stem."));

        if (!(naturalAutomateStem.generator() instanceof NoiseBasedChunkGenerator noiseGenerator)) {
            throw new IllegalStateException(
                    "RealScale Natural Automate Overworld is not a NoiseBasedChunkGenerator: "
                            + naturalAutomateStem.generator().getClass().getName());
        }

        String noiseSettings = noiseGenerator.generatorSettings().unwrapKey()
                .map(key -> key.location().toString())
                .orElse("<inline>");
        String dimensionType = naturalAutomateStem.type().unwrapKey()
                .map(key -> key.location().toString())
                .orElse("<direct>");

        if (!EXPECTED_NOISE_SETTINGS.equals(noiseSettings)) {
            throw new IllegalStateException(
                    "RealScale Natural Automate preset resolved the wrong noise settings: "
                            + noiseSettings + " (expected " + EXPECTED_NOISE_SETTINGS + ")");
        }
        if (!EXPECTED_DIMENSION_TYPE.equals(dimensionType)) {
            throw new IllegalStateException(
                    "RealScale Natural Automate preset resolved the wrong dimension type: "
                            + dimensionType + " (expected " + EXPECTED_DIMENSION_TYPE + ")");
        }

        Registry<LevelStem> currentStems = currentAccess.registryOrThrow(Registries.LEVEL_STEM);
        LevelStem previousOverworld = currentStems.get(LevelStem.OVERWORLD);
        if (previousOverworld == null) {
            throw new IllegalStateException("Cannot force Natural Automate: the current Overworld stem is missing.");
        }

        String previousGenerator = describeGenerator(previousOverworld.generator());
        String previousDimensionType = previousOverworld.type().unwrapKey()
                .map(key -> key.location().toString())
                .orElse("<direct>");

        // WorldDimensions.withOverworld copies the existing dimension registry,
        // replacing only minecraft:overworld with the preset's complete LevelStem.
        Registry<LevelStem> forcedStems = WorldDimensions.withOverworld(
                currentStems,
                naturalAutomateStem.type(),
                naturalAutomateStem.generator());

        RegistryAccess.Frozen forcedDimensionLayer =
                new RegistryAccess.ImmutableRegistryAccess(List.of(forcedStems)).freeze();
        RegistryAccess.Frozen existingReloadableLayer =
                this.registries.getLayer(RegistryLayer.RELOADABLE);

        // replaceFrom replaces every layer from DIMENSIONS onward. Pass the
        // original RELOADABLE layer explicitly so recipes, functions, and
        // other data-driven registries remain intact.
        this.registries = this.registries.replaceFrom(
                RegistryLayer.DIMENSIONS,
                forcedDimensionLayer,
                existingReloadableLayer);
        if (this.registries.getLayer(RegistryLayer.RELOADABLE) != existingReloadableLayer) {
            throw new IllegalStateException(
                    "Natural Automate installation unexpectedly changed the RELOADABLE registry layer.");
        }

        Registry<LevelStem> verifiedStems = this.registries.compositeAccess()
                .registryOrThrow(Registries.LEVEL_STEM);
        LevelStem verifiedOverworld = verifiedStems.get(LevelStem.OVERWORLD);
        if (verifiedOverworld == null
                || !EXPECTED_DIMENSION_TYPE.equals(verifiedOverworld.type().unwrapKey()
                        .map(key -> key.location().toString()).orElse("<direct>"))
                || !EXPECTED_NOISE_SETTINGS.equals(describeGenerator(verifiedOverworld.generator()))) {
            throw new IllegalStateException(
                    "RealScale Natural Automate Overworld replacement did not survive registry installation.");
        }

        REALSCALE_LOGGER.info(
                "REALSCALE_NATURAL_AUTOMATE_FORCED oldGenerator={} oldDimensionType={} "
                        + "newPreset={} newGenerator={} noiseSettings={} dimensionType={} biomeSource={}",
                previousGenerator,
                previousDimensionType,
                NATURAL_AUTOMATE_PRESET.location(),
                verifiedOverworld.generator().getClass().getSimpleName(),
                EXPECTED_NOISE_SETTINGS,
                EXPECTED_DIMENSION_TYPE,
                verifiedOverworld.generator().getBiomeSource().getClass().getName());

        if (!EXPECTED_NOISE_SETTINGS.equals(previousGenerator)
                || !EXPECTED_DIMENSION_TYPE.equals(previousDimensionType)) {
            REALSCALE_LOGGER.warn(
                    "REALSCALE_NATURAL_AUTOMATE_EXISTING_CHUNKS_NOTICE "
                            + "The saved world used another generator. Existing chunks will remain unchanged; "
                            + "newly generated chunks will use Natural Automate.");
        }
    }

    @Unique
    private static String describeGenerator(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        if (generator instanceof NoiseBasedChunkGenerator noiseGenerator) {
            return noiseGenerator.generatorSettings().unwrapKey()
                    .map(key -> key.location().toString())
                    .orElse("<inline-noise-settings>");
        }
        return generator.getClass().getName();
    }
}
