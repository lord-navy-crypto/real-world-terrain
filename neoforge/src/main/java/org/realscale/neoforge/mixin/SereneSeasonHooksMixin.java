package org.realscale.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.realscale.neoforge.compat.season.SeasonTemperatureScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Optional bridge for Serene Seasons 10.1.0.9 / MC 1.21.1, without a hard dependency.
 * Wrap the existing foreign methods rather than replacing their rules or competing
 * for the vanilla Redirect call sites. All positions passed to the original are physical.
 */
@Pseudo
@Mixin(targets="sereneseasons.season.SeasonHooks", remap=false)
public abstract class SereneSeasonHooksMixin {
    @WrapMethod(method="getBiomeTemperature(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/Holder;Lnet/minecraft/core/BlockPos;)F", remap=false)
    private static float realscale$temperatureReader(LevelReader level, Holder<Biome> biome, BlockPos pos, Operation<Float> original) {
        LevelReader previous = SeasonTemperatureScope.enter(level);
        try { return original.call(level, biome, pos); }
        finally { SeasonTemperatureScope.restore(previous); }
    }
    @WrapMethod(method="getBiomeTemperature(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/Holder;Lnet/minecraft/core/BlockPos;)F", remap=false)
    private static float realscale$temperatureLevel(Level level, Holder<Biome> biome, BlockPos pos, Operation<Float> original) {
        LevelReader previous = SeasonTemperatureScope.enter(level);
        try { return original.call(level, biome, pos); }
        finally { SeasonTemperatureScope.restore(previous); }
    }
    @WrapMethod(method="getPrecipitationAtTickIceAndSnowHook", remap=false)
    private static Biome.Precipitation realscale$precipitation(LevelReader level, Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        LevelReader previous = SeasonTemperatureScope.enter(level);
        try { return original.call(level, biome, pos); }
        finally { SeasonTemperatureScope.restore(previous); }
    }
    @WrapMethod(method="shouldFreezeWarmEnoughToRainHook", remap=false)
    private static boolean realscale$freeze(Biome biome, BlockPos pos, LevelReader level, Operation<Boolean> original) {
        LevelReader previous = SeasonTemperatureScope.enter(level);
        try { return original.call(biome, pos, level); }
        finally { SeasonTemperatureScope.restore(previous); }
    }
    @WrapMethod(method="shouldSnowHook", remap=false)
    private static boolean realscale$snow(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
        LevelReader previous = SeasonTemperatureScope.enter(level);
        try { return original.call(biome, level, pos); }
        finally { SeasonTemperatureScope.restore(previous); }
    }
    @WrapMethod(method="isRainingAtHook", remap=false)
    private static boolean realscale$rainAt(Level level, BlockPos pos, Operation<Boolean> original) {
        LevelReader previous = SeasonTemperatureScope.enter(level);
        try { return original.call(level, pos); }
        finally { SeasonTemperatureScope.restore(previous); }
    }
}
