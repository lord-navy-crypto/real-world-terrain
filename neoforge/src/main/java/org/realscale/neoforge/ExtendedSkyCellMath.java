package org.realscale.neoforge;

/** Conservative proof for a fully evaluated native noise cell; never camera-dependent. */
public final class ExtendedSkyCellMath {
    private ExtendedSkyCellMath() {}
    public static boolean allNonPositive(double[] density, int width, int height) {
        if (density == null || width <= 0 || height <= 0 ||
                (long)width * width * height != density.length) return false;
        for (double d : density)
            if (!Double.isFinite(d) || d > 0.0) return false;
        return true;
    }

    /** At every Y in the cell, the lowest possible center is at least the
     * lowest center at minY; check the upper packed-coordinate limit too. */
    public static boolean fluidBandSafe(int minY, int maxY, int maxPreliminaryY) {
        return minY <= maxY && ExtendedSkyMath.skyAquiferSafe(minY,maxPreliminaryY)
                && ExtendedSkyMath.maxCenterY(maxY) <= 2047;
    }
}
