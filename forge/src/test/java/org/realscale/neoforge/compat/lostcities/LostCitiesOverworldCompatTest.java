package org.realscale.neoforge.compat.lostcities;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LostCitiesOverworldCompatTest {
    @Test
    void explicitOverworldProfileTakesPrecedence() {
        assertEquals(
                "deceasedcraft_custom",
                LostCitiesOverworldCompat.resolveProfile("deceasedcraft_custom", "biosphere")
        );
    }

    @Test
    void inheritsProfileFromTheExistingLostCitiesDimension() {
        assertEquals(
                "biosphere",
                LostCitiesOverworldCompat.resolveProfile(null, "biosphere")
        );
    }

    @Test
    void fallsBackToStockProfileWhenNeitherDimensionHasAProfile() {
        assertEquals(
                "biosphere",
                LostCitiesOverworldCompat.resolveProfile(null, null)
        );
    }

    @Test
    void blankProfilesAreTreatedAsUnset() {
        assertEquals(
                "biosphere",
                LostCitiesOverworldCompat.resolveProfile("  ", " ")
        );
    }
}
