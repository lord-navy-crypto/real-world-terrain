package org.realscale.neoforge;

/**
 * Only existing native RenderSection construction may defer GL names.
 * The section graph, visibility, world data and worker tasks remain vanilla.
 */
public final class NativeSectionBufferScope {
    private static final ThreadLocal<Boolean> ACTIVE = new ThreadLocal<>();
    private NativeSectionBufferScope() {}

    public static boolean supports(String dimensionType, int minY, int height) {
        return ("realscale:realism_max_overworld".equals(dimensionType)
                    && minY == -64 && height == 2096)
                || ("realscale:extended_terrain_overworld".equals(dimensionType)
                    && minY == -2032 && height == 4064);
    }

    public static boolean active() {
        return Boolean.TRUE.equals(ACTIVE.get());
    }

    public static boolean enter() {
        boolean previous = active();
        ACTIVE.set(Boolean.TRUE);
        return previous;
    }

    public static void restore(boolean previous) {
        if (previous) ACTIVE.set(Boolean.TRUE);
        else ACTIVE.remove();
    }
}
