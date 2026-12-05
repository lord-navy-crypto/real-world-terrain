package org.realscale.neoforge;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The compatibility branch's authoritative Overworld surface, shared by cities and QA. */
@Mod.EventBusSubscriber(modid = "realscale")
public final class RealScaleTerrainAuthority {
    private static final Logger LOGGER = LogManager.getLogger("RealScale/TerrainAuthority");
    private static final Map<ServerLevel, ConcurrentHashMap<Long, Integer>> HEIGHTS = new WeakHashMap<>();
    private RealScaleTerrainAuthority() {}

    /** Validate the live Overworld configuration. The router may wrap density nodes in cache/interpolation nodes,
     * so custom-function execution is proven separately by markers emitted from the functions' compute methods. */
    public static void requireAuthority(ServerLevel level) {
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        java.util.List<String> failures = new java.util.ArrayList<>();
        if (!Level.OVERWORLD.equals(level.dimension())) failures.add("dimension=" + level.dimension());
        if (!(generator instanceof NoiseBasedChunkGenerator)) failures.add("generatorClass=" + generator.getClass().getName());
        if (generator instanceof NoiseBasedChunkGenerator noise
                && !noise.generatorSettings().unwrapKey()
                    .map(k -> k.location().toString().equals("realscale:natural_automate_v2"))
                    .orElse(false)) {
            failures.add("noiseSettings=" + noise.generatorSettings().unwrapKey()
                    .map(k -> k.location().toString()).orElse("<inline>"));
        }
        if (!(generator.getBiomeSource() instanceof SkyOceanBiomeSource)) {
            failures.add("biomeSource=" + generator.getBiomeSource().getClass().getName());
        }
        String dimensionType = level.dimensionTypeRegistration().unwrapKey()
                .map(k -> k.location().toString()).orElse("<direct>");
        if (!dimensionType.equals("realscale:realism_max_overworld")) {
            failures.add("dimensionType=" + dimensionType);
        }
        var finalDensity = chunks.randomState().router().finalDensity();
        if (finalDensity == null) failures.add("finalDensity=null");
        if (!failures.isEmpty()) {
            throw new IllegalStateException("REALSCALE_TERRAIN_AUTHORITY_FAILED: " + String.join("; ", failures));
        }
        LOGGER.info("REALSCALE_TERRAIN_FUNCTION_AUTHORITY "
                + "noiseSettings=realscale:natural_automate_v2 "
                + "dimensionType=realscale:realism_max_overworld "
                + "biomeSource={} finalDensityRuntimeClass={}",
                generator.getBiomeSource().getClass().getName(),
                finalDensity.getClass().getName());
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Level.OVERWORLD.equals(level.dimension())) return;
        requireAuthority(level);
    }

    /** Surface block Y before features, from the seed-bound RealScale noise router. */
    public static int surfaceY(ServerLevel level, int x, int z) {
        requireAuthority(level);
        ConcurrentHashMap<Long, Integer> cache;
        synchronized (HEIGHTS) {
            cache = HEIGHTS.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
        }
        if (cache.size() >= 16384) cache.clear();
        long key = (x & 0xffffffffL) | ((long) z << 32);
        return cache.computeIfAbsent(key, ignored -> {
            var chunks = level.getChunkSource();
            int y = chunks.getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                    level, chunks.randomState()) - 1;
            if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) {
                throw new IllegalStateException("REALSCALE_TERRAIN_AUTHORITY_FAILED: invalid base height " + y);
            }
            return y;
        });
    }
}
