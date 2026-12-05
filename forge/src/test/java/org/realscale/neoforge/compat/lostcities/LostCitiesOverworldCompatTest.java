package org.realscale.neoforge.compat.lostcities;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LostCitiesOverworldCompatTest {
    @Test
    void explicitOverworldProfileTakesPrecedence() {
        assertEquals(
                "deceasedcraft_custom",
                LostCitiesOverworldCompat.resolveProfile("deceasedcraft_custom", "biosphere", false)
        );
    }

    @Test
    void inheritsAnExistingSurfaceProfile() {
        assertEquals(
                "deceasedcraft_surface",
                LostCitiesOverworldCompat.resolveProfile(null, "deceasedcraft_surface", true)
        );
    }

    @Test
    void specialDimensionProfileFallsBackToStandardSurfaceCities() {
        assertEquals(
                "default",
                LostCitiesOverworldCompat.resolveProfile(null, "biosphere", false)
        );
    }

    @Test
    void fallsBackToStandardSurfaceCitiesWhenNoProfileExists() {
        assertEquals(
                "default",
                LostCitiesOverworldCompat.resolveProfile(null, null, false)
        );
    }

    @Test
    void blankProfilesAreTreatedAsUnset() {
        assertEquals(
                "default",
                LostCitiesOverworldCompat.resolveProfile("  ", " ", false)
        );
    }
}
