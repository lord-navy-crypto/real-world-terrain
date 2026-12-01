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

    /** Validate the live generator and seed-bound router, not just a preset name. */
    public static void requireAuthority(ServerLevel level) {
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        if (!Level.OVERWORLD.equals(level.dimension())
                || !(generator instanceof NoiseBasedChunkGenerator noise)
                || !noise.generatorSettings().unwrapKey()
                        .map(k -> k.location().toString().equals("realscale:natural_automate_v2"))
                        .orElse(false)
                || !(generator.getBiomeSource() instanceof SkyOceanBiomeSource)
                || !level.dimensionTypeRegistration().unwrapKey()
                        .map(k -> k.location().toString().equals("realscale:realism_max_overworld"))
                        .orElse(false)
                || !(chunks.randomState().router().finalDensity() instanceof GrandOverworldCaverns caverns)
                || !caverns.galleryV2()) {
            throw new IllegalStateException("REALSCALE_TERRAIN_AUTHORITY_FAILED: live Overworld generator or final density was replaced");
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Level.OVERWORLD.equals(level.dimension())) return;
        requireAuthority(level);
        LOGGER.info("REALSCALE_TERRAIN_FUNCTION_AUTHORITY finalDensity=GrandOverworldCaverns galleryV2=true noiseSettings=realscale:natural_automate_v2");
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
