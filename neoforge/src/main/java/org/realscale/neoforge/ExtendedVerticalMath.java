package org.realscale.neoforge;

/** Pure coordinate model for the opt-in Extended Terrain profile. */
public final class ExtendedVerticalMath {
    public static final int MIN_Y = -2032;
    public static final int MAX_Y_EXCLUSIVE = 2032;
    public static final int HEIGHT = MAX_Y_EXCLUSIVE - MIN_Y;
    public static final int SEA_LEVEL = 63;
    public static final int DEEP_LAVA_LEVEL = MIN_Y + 48;
    public static final int DEEP_DRY_CEILING = -96;
    public static final int CAVE_BOTTOM_MARGIN = 16;
    public static final int ROOF_BLOCKS = 31;
    public static final int DEEP_NETWORK_OFFSET = 1920;
    private ExtendedVerticalMath() {}

    // The density graph is height_signal + (63 - y) / 128 across the whole
    // dimension. Unlike an absolute sea-level cutoff this is local terrain depth.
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
    public static boolean deepGalleryCandidate(int y) {
        int shifted = y + DEEP_NETWORK_OFFSET;
        return y < -40 && shifted >= -42 && shifted <= 1702;
    }
    public static boolean deepDry(int y) { return y >= DEEP_LAVA_LEVEL && y < DEEP_DRY_CEILING; }
}
