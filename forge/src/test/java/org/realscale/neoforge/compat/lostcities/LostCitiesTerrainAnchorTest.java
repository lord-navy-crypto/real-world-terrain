package org.realscale.neoforge.compat.lostcities;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LostCitiesTerrainAnchorTest {
    @Test
    void cityGroundMatchesSampledTerrainForEveryCityLevel() {
        for (int cityLevel = 0; cityLevel <= 8; cityLevel++) {
            int surfaceY = 640;
            int groundLevel = LostCitiesTerrainAnchor.computeGroundLevel(surfaceY, cityLevel);
            assertEquals(surfaceY, groundLevel + cityLevel * 6);
        }
    }

    @Test
    void anchorSupportsNegativeTerrainHeights() {
        int surfaceY = -32;
        int cityLevel = 0;
        assertEquals(-32, LostCitiesTerrainAnchor.computeGroundLevel(surfaceY, cityLevel));
    }

    @Test
    void anchorPreservesLostCitiesSixBlockFloorSpacing() {
        int surfaceY = 388;
        int groundLevel = LostCitiesTerrainAnchor.computeGroundLevel(surfaceY, 7);
        assertEquals(surfaceY, groundLevel + 7 * 6);
        assertEquals(surfaceY + 6, groundLevel + 8 * 6);
    }
}
