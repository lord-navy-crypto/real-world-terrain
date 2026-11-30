package org.realscale.neoforge.compat.lostcities;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server-side controls for the optional Lost Cities integration.
 *
 * Structure-only mode is enabled by default: RealScale remains the owner of
 * natural terrain, while Lost Cities may place its city content on top.
 */
public final class LostCitiesCompatibilityConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue STRUCTURE_ONLY_MODE;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("lost_cities");

        STRUCTURE_ONLY_MODE = builder
                .comment(
                        "When enabled in a RealScale Overworld, Lost Cities keeps its city/building/street generation,",
                        "but skips its global city-surface leveling, outside-terrain shaping, and base terrain rewrites.",
                        "RealScale's World Preset, Noise Settings, Biome Source, mountains, ridges, valleys, and rivers remain authoritative.")
                .define("structureOnlyMode", true);

        builder.pop();
        SPEC = builder.build();
    }

    private LostCitiesCompatibilityConfig() {
    }

    public static boolean isStructureOnlyModeEnabled() {
        return STRUCTURE_ONLY_MODE.get();
    }
}
