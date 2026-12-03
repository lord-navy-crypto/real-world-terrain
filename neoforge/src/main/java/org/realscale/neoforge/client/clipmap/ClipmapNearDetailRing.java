package org.realscale.neoforge.client.clipmap;

/**
 * Independent two-block near-detail ring layered inside the existing six-LOD
 * far-field stack. It is deliberately bounded to ordinary near render ranges:
 * the ring must extend beyond vanilla's protected region to contribute pixels.
 */
public final class ClipmapNearDetailRing {
    public static final int GRID_CELLS = 256;
    public static final int CELL_SPACING_BLOCKS = 2;
    public static final int PAYLOAD_LEVEL_INDEX = 7;
    public static final long OUTER_HALF_EXTENT_BLOCKS = 256L;
    private static final int MAX_NEAR_RENDER_DISTANCE_CHUNKS = 14;

    private ClipmapNearDetailRing() {
    }

    /**
     * Returns null when the vanilla near field already has equally fine samples,
     * or when a 256-block ring would be hidden by the protected near region.
     */
    public static Plan plan(GeometryClipmapLayout.Layout layout) {
        if (layout == null
                || layout.baseCellSpacingBlocks() <= CELL_SPACING_BLOCKS
                || layout.nearRenderDistanceChunks() > MAX_NEAR_RENDER_DISTANCE_CHUNKS) {
            return null;
        }

        long innerHalfExtent = layout.effectiveInnerRadiusBlocks();
        if (innerHalfExtent < CELL_SPACING_BLOCKS
                || innerHalfExtent >= OUTER_HALF_EXTENT_BLOCKS
                || innerHalfExtent % CELL_SPACING_BLOCKS != 0L) {
            return null;
        }

        int parentLevel = -1;
        int parentSpacing = -1;
        for (GeometryClipmapLayout.Level level : layout.levels()) {
            long outerHalfExtent = level.outerBounds().widthX() / 2L;
            if (outerHalfExtent > OUTER_HALF_EXTENT_BLOCKS) {
                parentLevel = level.index();
                parentSpacing = Math.toIntExact(level.cellSpacingBlocks());
                break;
            }
        }
        if (parentLevel < 0 || parentSpacing <= CELL_SPACING_BLOCKS
                || parentSpacing % CELL_SPACING_BLOCKS != 0) {
            return null;
        }

        int parentStepCells = parentSpacing / CELL_SPACING_BLOCKS;
        int innerHalfCells = Math.toIntExact(innerHalfExtent / CELL_SPACING_BLOCKS);
        if (innerHalfCells < 1 || innerHalfCells >= GRID_CELLS / 2) return null;

        // At least four parent intervals participate in the outer geomorph.
        int morphBandCells = Math.max(8, parentStepCells * 4);
        return new Plan(innerHalfCells, parentLevel, parentSpacing,
                parentStepCells, morphBandCells);
    }

    /** Builds a 256-cell, 2-block grid aligned to the main clipmap's exact centre. */
    public static GeometryClipmapLayout.Level level(
            GeometryClipmapLayout.Layout layout, Plan plan) {
        if (layout == null || plan == null) {
            throw new IllegalArgumentException("layout and detail-ring plan are required");
        }
        GeometryClipmapLayout.Level base = layout.levels().get(0);
        long half = OUTER_HALF_EXTENT_BLOCKS;
        GeometryClipmapLayout.Bounds outer = new GeometryClipmapLayout.Bounds(
                base.centerX() - half, base.centerZ() - half,
                base.centerX() + half, base.centerZ() + half);
        if (!outer.contains(base.innerBounds())) {
            throw new IllegalArgumentException(
                    "two-block detail ring does not contain the protected near-field hole");
        }
        long vertices = (long) (GRID_CELLS + 1) * (GRID_CELLS + 1);
        return new GeometryClipmapLayout.Level(0, CELL_SPACING_BLOCKS,
                base.centerX(), base.centerZ(), outer, base.innerBounds(),
                new GeometryClipmapLayout.UpdatePlan(0, 0, vertices, true));
    }

    /** Whether a main LOD ring extends beyond the detail ring's outer boundary. */
    public static boolean shouldRenderMainLevel(
            GeometryClipmapLayout.Layout layout, int levelIndex, Plan plan) {
        if (layout == null || plan == null
                || levelIndex < 0 || levelIndex >= layout.levels().size()) return false;
        long outerHalfExtent =
                layout.levels().get(levelIndex).outerBounds().widthX() / 2L;
        return outerHalfExtent > OUTER_HALF_EXTENT_BLOCKS;
    }

    /**
     * Main-ring inner hole in cells. It preserves the original nested boundary,
     * expanding it only when the detail ring replaces one or more finer LODs.
     */
    public static int mainHoleRadiusCells(
            GeometryClipmapLayout.Layout layout, int levelIndex, Plan plan) {
        if (!shouldRenderMainLevel(layout, levelIndex, plan)) {
            throw new IllegalArgumentException("main LOD is fully covered by the detail ring");
        }
        GeometryClipmapLayout.Level level = layout.levels().get(levelIndex);
        long existingInnerHalf = levelIndex == 0
                ? layout.effectiveInnerRadiusBlocks()
                : layout.levels().get(levelIndex - 1).outerBounds().widthX() / 2L;
        long requiredInnerHalf = Math.max(
                existingInnerHalf, OUTER_HALF_EXTENT_BLOCKS);
        long spacing = level.cellSpacingBlocks();
        if (requiredInnerHalf % spacing != 0L) {
            throw new IllegalStateException("detail/main ring boundary is not grid aligned");
        }
        int cells = Math.toIntExact(requiredInnerHalf / spacing);
        if (cells >= layout.gridCells() / 2) {
            throw new IllegalStateException("detail ring leaves no main LOD surface");
        }
        return cells;
    }

    public record Plan(int innerHalfCells, int parentLevelIndex,
            int parentSpacingBlocks, int parentStepCells, int morphBandCells) {
        public Plan {
            if (innerHalfCells < 1 || innerHalfCells >= GRID_CELLS / 2
                    || parentLevelIndex < 0 || parentSpacingBlocks <= CELL_SPACING_BLOCKS
                    || parentStepCells < 2 || morphBandCells < 1) {
                throw new IllegalArgumentException("invalid two-block detail-ring plan");
            }
        }
    }
}
