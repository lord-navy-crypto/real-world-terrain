package org.realscale.neoforge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/** Public, read-only coordinate adapter. Never modifies BlockPos or loads chunks for altitude.
 * Surface depth queries require an available column; callers choose their own habitat/fluid checks. */
public final class VerticalEcology {
    public static final String EXTENDED_DIMENSION = "realscale:extended_terrain_overworld";
    private VerticalEcology() {}

    public static boolean isExtended(LevelReader reader) {
        Level level = reader instanceof Level l ? l
            : reader instanceof WorldGenRegion region ? region.getLevel() : null;
        return level != null && reader.getMinBuildHeight()==ExtendedVerticalMath.MIN_Y
            && reader.getHeight()==ExtendedVerticalMath.HEIGHT
            && level.dimensionTypeRegistration().unwrapKey()
                .map(k -> EXTENDED_DIMENSION.equals(k.location().toString())).orElse(false);
    }
    public static int seaLevel(LevelReader level) {
        return isExtended(level) ? ExtendedVerticalMath.SEA_LEVEL : level.getSeaLevel();
    }
    public static int elevation(LevelReader level,int physicalY) { return physicalY-seaLevel(level); }
    public static int legacyY(LevelReader level,int physicalY) {
        return isExtended(level) ? ExtendedVerticalMath.legacyY(physicalY) : physicalY;
    }
    public static int physicalY(LevelReader level,int legacyY) {
        return isExtended(level) ? ExtendedVerticalMath.translateLegacyY(legacyY) : legacyY;
    }
    /** Positive = beneath supplied solid surface, zero = on surface. Does not fetch chunks. */
    public static int localDepth(int physicalY,int solidSurfaceY) { return solidSurfaceY-physicalY; }
    /** Caller must already have an available column (worldgen or loaded chunk). */
    public static int solidSurfaceY(LevelReader level,int x,int z,Heightmap.Types heightmap) {
        return level.getHeight(heightmap,x,z)-1;
    }
    public static boolean warmEnoughToRain(Biome biome,LevelReader level,BlockPos pos) {
        if (!isExtended(level)) return biome.warmEnoughToRain(pos);
        return temperature(biome,level,pos)>=0.15F;
    }
    /** Uncached virtual temperature: high virtual Y must never enter packed-position caches. */
    public static float temperature(Biome biome,LevelReader level,BlockPos physicalPos) {
        BlockPos climatePos=isExtended(level)
            ? physicalPos.atY(ExtendedVerticalMath.legacyY(physicalPos.getY())) : physicalPos;
        return ((VerticalBiomeClimate) (Object) biome).realscale$temperatureAt(climatePos);
    }
    public static Biome.Precipitation precipitation(Biome biome,LevelReader level,BlockPos pos) {
        if (!isExtended(level)) return biome.getPrecipitationAt(pos);
        if (!biome.hasPrecipitation()) return Biome.Precipitation.NONE;
        return warmEnoughToRain(biome,level,pos)?Biome.Precipitation.RAIN:Biome.Precipitation.SNOW;
    }
}
