package org.realscale.neoforge;

/** Independent exact cache-counter policy; timing alone does not count every voxel. */
final class DensityProfilePolicy28 {
    private DensityProfilePolicy28() {}
    static boolean cacheCounters(boolean timingEnabled, boolean studioWorldgen, String explicit) {
        return timingEnabled && (explicit==null ? studioWorldgen : Boolean.parseBoolean(explicit));
    }
}
