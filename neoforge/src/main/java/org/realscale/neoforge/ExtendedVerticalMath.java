package org.realscale.neoforge;

/** Sea-relative coordinate contract for the opt-in Extended Terrain profile. */
public final class ExtendedVerticalMath {
    public static final int MIN_Y = -2032;
    public static final int MAX_Y_EXCLUSIVE = 2032;
    public static final int HEIGHT = MAX_Y_EXCLUSIVE - MIN_Y;
    public static final int LEGACY_MIN_Y = -64;
    public static final int LEGACY_SEA_LEVEL = 63;
    public static final int COORDINATE_SHIFT = MIN_Y - LEGACY_MIN_Y;
    public static final int SEA_LEVEL = LEGACY_SEA_LEVEL + COORDINATE_SHIFT;
    public static final int LAVA_LEVEL = SEA_LEVEL - 117;
    public static final int CAVE_BOTTOM_MARGIN = 16;
    public static final int ROOF_BLOCKS = 31;
    public static final int HIGHLAND_START = 256;
    public static final double HIGHLAND_SCALE = 2.1;
    public static final int MAX_RELIEF = 3872;
    private ExtendedVerticalMath() {}
    public static boolean isSettingsId(String id) {
        return "realscale:extended_terrain".equals(id) || "realscale:geomorph_72_extended".equals(id)
                || "realscale:geomorph_72_smooth_extended".equals(id)
                || "realscale:geomorph_100_extended".equals(id)
                || "realscale:geomorph_100_calibrated_extended".equals(id)
                || "realscale:geomorph_100_spatial_extended".equals(id)
                || "realscale:geomorph_100_adaptive_extended".equals(id)
                || "realscale:geomorph_120_extreme_extended".equals(id)
                || "realscale:geomorph_120_hydrology_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v2_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v3_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v4_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v5_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v6_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v7_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v8_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v9_extended".equals(id)
                || "realscale:geomorph_120_hydrology_v10_extended".equals(id);
    }

    public static int translateLegacyY(int y) { return y + COORDINATE_SHIFT; }
    public static int legacyY(int physicalY) { return physicalY - COORDINATE_SHIFT; }
    public static int elevation(int y) { return y - SEA_LEVEL; }
    public static double expandedElevation(double altitude) {
        return Math.min(MAX_RELIEF, altitude + (HIGHLAND_SCALE-1)*Math.max(0, altitude-HIGHLAND_START));
    }
    /** Inverse slope for legacy cave topology; no clamping at the summit. */
    public static double canonicalCaveY(int y) {
        double altitude=elevation(y);
        return LEGACY_SEA_LEVEL+(altitude<=HIGHLAND_START ? altitude
                : HIGHLAND_START+(altitude-HIGHLAND_START)/HIGHLAND_SCALE);
    }
    /** The inverse is integer-valued below the highland threshold, including
     * negative coordinates; above it the result is nonnegative. Truncation
     * therefore equals floor for every int physical coordinate. */
    static int canonicalCaveFloor(double canonicalFromIntegerY) {
        return (int)canonicalFromIntegerY;
    }
    // Extended density = expanded altitude/128 + (sea-y)/128.
    public static double depthFromDensity(double base) { return base * 128.0; }
    public static boolean buried(double base) {
        return Double.isFinite(base) && depthFromDensity(base) >= ROOF_BLOCKS;
    }
    public static boolean underground(int y, int localSurfaceY) {
        return y >= MIN_Y && y < MAX_Y_EXCLUSIVE && y < localSurfaceY;
    }
    public static boolean safeCave(int y, double base) {
        return y >= MIN_Y + CAVE_BOTTOM_MARGIN && y < MAX_Y_EXCLUSIVE && buried(base);
    }
}

