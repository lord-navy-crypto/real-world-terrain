package org.realscale.neoforge;

import org.realscale.neoforge.EcologyDistributionMath.Habitat;

/** Runs in CI with javac only, without loading NeoForge or Minecraft. */
public final class EcologyDistributionMathSmoke {
    private EcologyDistributionMathSmoke() {}

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        int sites = 0;
        for (Habitat habitat : Habitat.values()) {
            double min = 1.0, max = 0.0, patchMin = 1.0, patchMax = 0.0;
            for (int x = -4096; x <= 4096; x += 131) {
                for (int z = -4096; z <= 4096; z += 173) {
                    double p = EcologyDistributionMath.placementProbability(habitat, x, 90, z);
                    double same = EcologyDistributionMath.placementProbability(habitat, x, 90, z);
                    require(Double.isFinite(p) && p >= 0.0 && p <= 1.0,
                            "Unbounded probability " + habitat);
                    require(Double.doubleToLongBits(p) == Double.doubleToLongBits(same),
                            "Nondeterministic probability " + habitat);
                    min = Math.min(min, p);
                    max = Math.max(max, p);
                    double index = EcologyDistributionMath.patchIndex(habitat, x, z);
                    patchMin = Math.min(patchMin, index);
                    patchMax = Math.max(patchMax, index);
                    sites++;
                }
            }
            // Patch diversity is independent of altitude preference. At y=90,
            // deliberately sparse alpine habitats have much smaller absolute
            // placement probability swings than humid lowland forests.
            require(patchMax - patchMin >= 0.20,
                    "No macro patch diversity: " + habitat);
            require(max - min >= 0.04,
                    "No spatial variation after altitude gating: " + habitat);
            // Both sides of zero and a chunk edge are smoothly interpolated.
            for (int x : new int[] {-769, -513, -129, -17, -16, -1, 0, 15, 16, 127, 768}) {
                double a = EcologyDistributionMath.patchIndex(habitat, x, -17);
                double b = EcologyDistributionMath.patchIndex(habitat, x + 1, -17);
                require(Math.abs(a - b) < 0.02,
                        "Patch seam or spike at " + x + ", habitat " + habitat);
            }
        }
        require(EcologyDistributionMath.altitudeFactor(Habitat.TROPICAL_RAINFOREST, 90)
                > EcologyDistributionMath.altitudeFactor(Habitat.TROPICAL_RAINFOREST, 650),
                "High tropical crowns should become less frequent at high altitudes");
        require(EcologyDistributionMath.altitudeFactor(Habitat.SAVANNA_CANOPY, 130)
                > EcologyDistributionMath.altitudeFactor(Habitat.SAVANNA_CANOPY, 750),
                "Warm lowland canopy preference missing");
        require(EcologyDistributionMath.altitudeFactor(Habitat.ALPINE_TUNDRA, 700)
                > EcologyDistributionMath.altitudeFactor(Habitat.ALPINE_TUNDRA, 75),
                "Alpine high-elevation preference missing");
        require(EcologyDistributionMath.aquaticDepthSuitable(
                Habitat.COASTAL_SEAGRASS, 59, 63),
                "Shallow ocean vegetation must remain allowed");
        require(!EcologyDistributionMath.aquaticDepthSuitable(
                Habitat.COASTAL_SEAGRASS, 15, 63),
                "Deep-ocean seagrass incorrectly accepted");
        require(!EcologyDistributionMath.aquaticDepthSuitable(
                Habitat.ESTUARY_SHALLOWS, 45, 63),
                "Deep estuary vegetation incorrectly accepted");
        require(EcologyDistributionMath.aquaticDepthSuitable(
                Habitat.FRESHWATER_BED, 600, 63),
                "High-altitude freshwater incorrectly rejected");
        require(EcologyDistributionMath.aquaticDepthSuitable(
                Habitat.CORAL_REEF_FLOOR, 44, 63),
                "Ordinary warm reef depth rejected");
        require(!EcologyDistributionMath.aquaticDepthSuitable(
                Habitat.CORAL_REEF_FLOOR, 12, 63),
                "Abyssal coral proxy incorrectly accepted");
        // A single world remains deterministic; two different world seeds
        // must not share the identical ecological macro-patch map.
        for (Habitat h : Habitat.values()) {
            double first = EcologyDistributionMath.patchIndex(h, 1536, -720, 785312L);
            double repeated = EcologyDistributionMath.patchIndex(h, 1536, -720, 785312L);
            double second = EcologyDistributionMath.patchIndex(h, 1536, -720, 20261015L);
            require(Double.doubleToLongBits(first) == Double.doubleToLongBits(repeated),
                    "World seed reproducibility failed: " + h);
            require(Math.abs(first - second) > 1.0e-7,
                    "Ecological patch field does not respond to world seed: " + h);
            for (int x : new int[] {-769, -16, -1, 0, 15, 127, 768}) {
                double left = EcologyDistributionMath.patchIndex(h, x, -33, 785312L);
                double right = EcologyDistributionMath.patchIndex(h, x + 1, -33, 785312L);
                require(Math.abs(left - right) < 0.02,
                        "World-seeded patch seam at " + x + ", " + h);
            }
        }
        require(EcologyDistributionMath.patchIndex(Habitat.TROPICAL_RAINFOREST, 1000, 2000)
                != EcologyDistributionMath.patchIndex(Habitat.DESERT_OUTCROPS, 1000, 2000),
                "Independent habitat salt missing");
        require(EcologyDistributionMath.marineHabitatDepthSuitable("WARM_REEF_GARDEN",45,63),"warm reef shelf");
        require(!EcologyDistributionMath.marineHabitatDepthSuitable("WARM_REEF_GARDEN",-10,63),"deep warm reef");
        require(EcologyDistributionMath.marineHabitatDepthSuitable("COLD_WATER_REEF",-10,63),"deep cold reef");
        require(!EcologyDistributionMath.marineHabitatDepthSuitable("KELP_MEADOW",-10,63),"deep kelp");
        require(!EcologyDistributionMath.aquaticDepthSuitable(Habitat.COASTAL_SEAGRASS,Integer.MIN_VALUE,Integer.MAX_VALUE),"overflow depth");
        System.out.println("ECOLOGY_SPATIAL_DENSITY_PASS " + Habitat.values().length
                + " habitats, " + sites + " deterministic coordinates, no seams");
    }
}
