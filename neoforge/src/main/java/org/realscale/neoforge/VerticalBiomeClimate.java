package org.realscale.neoforge;
import net.minecraft.core.BlockPos;
/** Access to the original, uncached biome altitude-temperature calculation. */
public interface VerticalBiomeClimate {
    float realscale$temperatureAt(BlockPos climatePos);
}
