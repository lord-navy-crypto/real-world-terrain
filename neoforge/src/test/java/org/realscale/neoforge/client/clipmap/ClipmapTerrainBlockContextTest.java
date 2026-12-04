package org.realscale.neoforge.client.clipmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ClipmapTerrainBlockContextTest {
    @Test
    void usesTheCellCentreRatherThanIndividualTriangleVertexPositions() {
        ClipmapTerrainBlockContext context = ClipmapTerrainBlockContext.forCell(
                127, 128, 256, 2, 96.9f);

        assertEquals(-1, context.x());
        assertEquals(96, context.y());
        assertEquals(1, context.z());
    }

    @Test
    void neighbouringCellsReceiveDistinctGridAlignedCentres() {
        ClipmapTerrainBlockContext left = ClipmapTerrainBlockContext.forCell(
                126, 80, 256, 4, 200.0f);
        ClipmapTerrainBlockContext right = ClipmapTerrainBlockContext.forCell(
                127, 80, 256, 4, 200.0f);

        assertEquals(4, right.x() - left.x());
        assertEquals(left.y(), right.y());
        assertEquals(left.z(), right.z());
    }

    @Test
    void theSameCellProducesTheSameContextForBothTriangles() {
        ClipmapTerrainBlockContext firstTriangle = ClipmapTerrainBlockContext.forCell(
                42, 91, 256, 2, 317.25f);
        ClipmapTerrainBlockContext secondTriangle = ClipmapTerrainBlockContext.forCell(
                42, 91, 256, 2, 317.25f);

        assertEquals(firstTriangle, secondTriangle);
    }

    @Test
    void rejectsInvalidCellCoordinatesSpacingAndHeight() {
        assertThrows(IllegalArgumentException.class, () ->
                ClipmapTerrainBlockContext.forCell(-1, 0, 256, 2, 10.0f));
        assertThrows(IllegalArgumentException.class, () ->
                ClipmapTerrainBlockContext.forCell(0, 256, 256, 2, 10.0f));
        assertThrows(IllegalArgumentException.class, () ->
                ClipmapTerrainBlockContext.forCell(0, 0, 256, 0, 10.0f));
        assertThrows(IllegalArgumentException.class, () ->
                ClipmapTerrainBlockContext.forCell(0, 0, 256, 2, Float.NaN));
    }
}
