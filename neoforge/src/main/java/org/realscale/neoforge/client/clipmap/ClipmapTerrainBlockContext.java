package org.realscale.neoforge.client.clipmap;

/**
 * Stable Iris block metadata for one synthetic Geometry Clipmap surface cell.
 *
 * <p>All vertices in the cell's two triangles must use this same centre, just
 * as every vertex of a vanilla block shares one mc_midBlock value.
 */
public record ClipmapTerrainBlockContext(int x, int y, int z) {
    public static ClipmapTerrainBlockContext forCell(
            int cellX, int cellZ, int gridCells, int spacingBlocks, float centreHeight) {
        if (gridCells < 1 || cellX < 0 || cellX >= gridCells
                || cellZ < 0 || cellZ >= gridCells || spacingBlocks < 1
                || !Float.isFinite(centreHeight)) {
            throw new IllegalArgumentException("invalid clipmap terrain-cell block context");
        }
        double halfGrid = gridCells * 0.5d;
        double centreX = (cellX + 0.5d - halfGrid) * spacingBlocks;
        double centreZ = (cellZ + 0.5d - halfGrid) * spacingBlocks;
        return new ClipmapTerrainBlockContext(
                floorToInt(centreX), floorToInt(centreHeight), floorToInt(centreZ));
    }

    private static int floorToInt(double value) {
        if (!Double.isFinite(value) || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("clipmap block context coordinate is out of range");
        }
        return (int) Math.floor(value);
    }
}
