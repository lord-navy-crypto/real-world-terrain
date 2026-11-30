package org.realscale.neoforge.compat.lostcities;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraftforge.event.server.ServerStartedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.realscale.neoforge.MountainReliefDensity;
import org.realscale.neoforge.TerrainArchetypeDensity;

/**
 * CI-only, read-only measurement of the actual RealScale noise terrain.
 *
 * The probe samples ChunkGenerator.getBaseHeight() from the live server's
 * selected NoiseBasedChunkGenerator. It does not infer terrain from Lost
 * Cities' city-ground anchors, nor does it generate a synthetic heightmap.
 *
 * The macro grid spans 65.5 km at 1,024-block spacing. This is wide enough
 * to exercise the 4.8-34.3 km fitted Natural Automate morphology wavelengths.
 * A second local grid checks 64-block scale relief near world origin.
 */
public final class TerrainReliefProbe {
    private static final Logger LOGGER = LogManager.getLogger("RealScale/TerrainReliefProbe");

    private static final int MACRO_SIDE = 65;
    private static final int MACRO_STEP = 1_024;
    private static final int MACRO_START = -32_768;

    private static final int LOCAL_SIDE = 33;
    private static final int LOCAL_STEP = 64;
    private static final int LOCAL_START = -1_024;

    private static final String EXPECTED_SETTINGS = "realscale:natural_automate_v2";

    private TerrainReliefProbe() {
    }

    public static void onServerStarted(ServerStartedEvent event) {
        if (!Boolean.getBoolean("realscale.terrainprobe.test")) {
            return;
        }

        try {
            run(event.getServer().overworld());
        } catch (Throwable exception) {
            LOGGER.error("REALSCALE_TERRAIN_RELIEF_FAILED reason=probe_exception", exception);
        }
    }

    private static void run(ServerLevel level) throws IOException {
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) {
            LOGGER.error("REALSCALE_TERRAIN_RELIEF_FAILED reason=not_noise_based_generator generator={}",
                    level.getChunkSource().getGenerator().getClass().getName());
            return;
        }

        String settingsKey = generator.generatorSettings().unwrapKey()
                .map(key -> key.location().toString())
                .orElse("<unkeyed>");
        String biomeSourceClass = generator.getBiomeSource().getClass().getName();
        if (!EXPECTED_SETTINGS.equals(settingsKey)) {
            LOGGER.info(
                    "REALSCALE_TERRAIN_RELIEF_SKIPPED reason=unexpected_settings settings={}",
                    settingsKey);
            return;
        }
        NoiseGeneratorSettings settings = generator.generatorSettings().value();

        AtomicInteger terrainArchetypeNodes = new AtomicInteger();
        AtomicInteger mountainReliefNodes = new AtomicInteger();
        DensityFunction.Visitor visitor = function -> {
            if (function instanceof TerrainArchetypeDensity) {
                terrainArchetypeNodes.incrementAndGet();
            }
            if (function instanceof MountainReliefDensity) {
                mountainReliefNodes.incrementAndGet();
            }
            return function;
        };

        settings.noiseRouter().depth().mapAll(visitor);
        settings.noiseRouter().initialDensityWithoutJaggedness().mapAll(visitor);
        settings.noiseRouter().finalDensity().mapAll(visitor);

        StringBuilder csv = new StringBuilder(256 * 1024);
        csv.append("scale,x,z,base_surface_y\n");

        GridStats macro = sampleGrid(
                generator, level, MACRO_START, MACRO_STEP, MACRO_SIDE, "macro", csv);
        GridStats local = sampleGrid(
                generator, level, LOCAL_START, LOCAL_STEP, LOCAL_SIDE, "local", csv);

        Files.writeString(
                Path.of("realscale-terrain-relief.csv"),
                csv,
                StandardCharsets.UTF_8);

        boolean frameworkPresent = EXPECTED_SETTINGS.equals(settingsKey)
                && terrainArchetypeNodes.get() > 0
                && mountainReliefNodes.get() > 0;

        // A genuine macro-landform pass must have substantial percentile
        // relief, non-trivial spatial variation, and many distinct heights.
        // These thresholds deliberately reject the previous 16-block test
        // window as insufficient evidence of RealScale mountain/valley relief.
        boolean macroReliefPresent = macro.p95 - macro.p05 >= 48.0
                && macro.standardDeviation >= 12.0
                && macro.uniqueHeights >= 32
                && macro.meanAdjacentDelta >= 3.0;

        boolean localReliefPresent = local.uniqueHeights >= 8
                && local.max - local.min >= 6;

        LOGGER.info(
                "REALSCALE_TERRAIN_RELIEF_METRICS settings={} generator={} biomeSource={} "
                        + "terrainArchetypeNodes={} mountainReliefNodes={} "
                        + "macroSamples={} macroMin={} macroMax={} macroRange={} "
                        + "macroP05={} macroP50={} macroP95={} macroP95P05={} "
                        + "macroStdDev={} macroMeanAdjacentDelta={} macroUniqueHeights={} "
                        + "macroRidgePeaks={} macroValleyPits={} "
                        + "localSamples={} localMin={} localMax={} localRange={} "
                        + "localP05={} localP95={} localStdDev={} localUniqueHeights={}",
                settingsKey,
                generator.getClass().getSimpleName(),
                biomeSourceClass,
                terrainArchetypeNodes.get(),
                mountainReliefNodes.get(),
                macro.count,
                macro.min,
                macro.max,
                macro.max - macro.min,
                format(macro.p05),
                format(macro.p50),
                format(macro.p95),
                format(macro.p95 - macro.p05),
                format(macro.standardDeviation),
                format(macro.meanAdjacentDelta),
                macro.uniqueHeights,
                macro.ridgePeaks,
                macro.valleyPits,
                local.count,
                local.min,
                local.max,
                local.max - local.min,
                format(local.p05),
                format(local.p95),
                format(local.standardDeviation),
                local.uniqueHeights);

        if (frameworkPresent && macroReliefPresent && localReliefPresent) {
            LOGGER.info(
                    "REALSCALE_TERRAIN_RELIEF_PASS settings={} macroP95P05={} "
                            + "macroStdDev={} macroMeanAdjacentDelta={} localRange={} "
                            + "terrainArchetypeNodes={} mountainReliefNodes={} csv=realscale-terrain-relief.csv",
                    settingsKey,
                    format(macro.p95 - macro.p05),
                    format(macro.standardDeviation),
                    format(macro.meanAdjacentDelta),
                    local.max - local.min,
                    terrainArchetypeNodes.get(),
                    mountainReliefNodes.get());
        } else {
            LOGGER.error(
                    "REALSCALE_TERRAIN_RELIEF_FAILED reason=acceptance_threshold "
                            + "frameworkPresent={} macroReliefPresent={} localReliefPresent={} "
                            + "settings={} macroP95P05={} macroStdDev={} "
                            + "macroMeanAdjacentDelta={} macroUniqueHeights={} localRange={} "
                            + "localUniqueHeights={} terrainArchetypeNodes={} mountainReliefNodes={}",
                    frameworkPresent,
                    macroReliefPresent,
                    localReliefPresent,
                    settingsKey,
                    format(macro.p95 - macro.p05),
                    format(macro.standardDeviation),
                    format(macro.meanAdjacentDelta),
                    macro.uniqueHeights,
                    local.max - local.min,
                    local.uniqueHeights,
                    terrainArchetypeNodes.get(),
                    mountainReliefNodes.get());
        }
    }

    private static GridStats sampleGrid(
            NoiseBasedChunkGenerator generator,
            ServerLevel level,
            int start,
            int step,
            int side,
            String scale,
            StringBuilder csv) {
        int[] heights = new int[side * side];
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        Set<Integer> unique = new HashSet<>();

        int index = 0;
        for (int zi = 0; zi < side; zi++) {
            int z = start + zi * step;
            for (int xi = 0; xi < side; xi++) {
                int x = start + xi * step;
                int height = generator.getBaseHeight(
                        x,
                        z,
                        Heightmap.Types.WORLD_SURFACE_WG,
                        level,
                        level.getChunkSource().randomState());
                heights[index++] = height;
                min = Math.min(min, height);
                max = Math.max(max, height);
                unique.add(height);
                csv.append(scale).append(',')
                        .append(x).append(',')
                        .append(z).append(',')
                        .append(height).append('\n');
            }
        }

        double sum = 0.0;
        for (int height : heights) {
            sum += height;
        }
        double mean = sum / heights.length;

        double squared = 0.0;
        for (int height : heights) {
            double delta = height - mean;
            squared += delta * delta;
        }
        double standardDeviation = Math.sqrt(squared / heights.length);

        int[] sorted = heights.clone();
        java.util.Arrays.sort(sorted);
        double p05 = percentile(sorted, 0.05);
        double p50 = percentile(sorted, 0.50);
        double p95 = percentile(sorted, 0.95);

        double adjacentDeltaSum = 0.0;
        int adjacentPairs = 0;
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                int current = heights[z * side + x];
                if (x + 1 < side) {
                    adjacentDeltaSum += Math.abs(current - heights[z * side + x + 1]);
                    adjacentPairs++;
                }
                if (z + 1 < side) {
                    adjacentDeltaSum += Math.abs(current - heights[(z + 1) * side + x]);
                    adjacentPairs++;
                }
            }
        }
        double meanAdjacentDelta = adjacentPairs == 0
                ? 0.0
                : adjacentDeltaSum / adjacentPairs;

        int ridgePeaks = 0;
        int valleyPits = 0;
        for (int z = 1; z < side - 1; z++) {
            for (int x = 1; x < side - 1; x++) {
                int center = heights[z * side + x];
                int neighbourSum = 0;
                boolean higherThanAll = true;
                boolean lowerThanAll = true;
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dz == 0) {
                            continue;
                        }
                        int neighbour = heights[(z + dz) * side + x + dx];
                        neighbourSum += neighbour;
                        higherThanAll &= center > neighbour;
                        lowerThanAll &= center < neighbour;
                    }
                }
                double neighbourMean = neighbourSum / 8.0;
                if (higherThanAll && center - neighbourMean >= 8.0) {
                    ridgePeaks++;
                }
                if (lowerThanAll && neighbourMean - center >= 8.0) {
                    valleyPits++;
                }
            }
        }

        return new GridStats(
                heights.length,
                min,
                max,
                p05,
                p50,
                p95,
                standardDeviation,
                meanAdjacentDelta,
                unique.size(),
                ridgePeaks,
                valleyPits);
    }

    private static double percentile(int[] sorted, double percentile) {
        double position = percentile * (sorted.length - 1);
        int lower = (int) Math.floor(position);
        int upper = (int) Math.ceil(position);
        if (lower == upper) {
            return sorted[lower];
        }
        double fraction = position - lower;
        return sorted[lower] * (1.0 - fraction) + sorted[upper] * fraction;
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private record GridStats(
            int count,
            int min,
            int max,
            double p05,
            double p50,
            double p95,
            double standardDeviation,
            double meanAdjacentDelta,
            int uniqueHeights,
            int ridgePeaks,
            int valleyPits) {
    }
}
