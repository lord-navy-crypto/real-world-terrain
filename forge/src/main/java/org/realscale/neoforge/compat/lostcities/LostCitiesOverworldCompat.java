package org.realscale.neoforge.compat.lostcities;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraftforge.fml.ModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Supplies a surface-compatible Lost Cities profile only to RealScale
 * Overworld world-generation calls. It does not mutate Lost Cities' global
 * dimension/profile configuration.
 */
public final class LostCitiesOverworldCompat {
    private static final Logger LOGGER = LogManager.getLogger("RealScale/LostCitiesCompat");
    private static final String DEFAULT_PROFILE = "default";

    private static final ThreadLocal<ServerLevel> ACTIVE_REAL_SCALE_OVERWORLD = new ThreadLocal<>();
    private static final Map<ServerLevel, String> PROFILE_BY_LEVEL =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicInteger TEST_FEATURE_PLACE_LOGS = new AtomicInteger();
    private static final AtomicInteger TEST_PROFILE_HOOK_LOGS = new AtomicInteger();

    private LostCitiesOverworldCompat() {
    }

    /**
     * Marks the current LostCityFeature.getDimensionInfo call as eligible only
     * when it comes from an actual RealScale Overworld chunk-generation region.
     */
    public static void recordFeaturePlace(WorldGenLevel world) {
        if (!Boolean.getBoolean("realscale.lostcities.test")) {
            return;
        }
        ServerLevel level = world == null ? null : world.getLevel();
        String dimension = level == null ? "<null>" : level.dimension().location().toString();
        String dimensionType = level == null
                ? "<null>"
                : level.dimensionTypeRegistration().unwrapKey()
                        .map(key -> key.location().toString())
                        .orElse("<unkeyed>");
        int count = TEST_FEATURE_PLACE_LOGS.incrementAndGet();
        if (count <= 32) {
            LOGGER.info(
                    "REALSCALE_LOSTCITIES_FEATURE_PLACE count={} dimension={} dimensionType={} worldClass={}",
                    count, dimension, dimensionType, world == null ? "<null>" : world.getClass().getName());
        }
    }

    public static void beginProfileResolution(WorldGenLevel world) {
        ACTIVE_REAL_SCALE_OVERWORLD.remove();
        boolean worldGenRegion = world instanceof WorldGenRegion;
        boolean realScaleOverworld = isRealScaleOverworld(world);
        boolean lostCitiesLoaded = ModList.get().isLoaded("lostcities");

        if (Boolean.getBoolean("realscale.lostcities.test")) {
            ServerLevel level = world == null ? null : world.getLevel();
            String dimension = level == null ? "<null>" : level.dimension().location().toString();
            String dimensionType = level == null
                    ? "<null>"
                    : level.dimensionTypeRegistration().unwrapKey()
                            .map(key -> key.location().toString())
                            .orElse("<unkeyed>");
            int count = TEST_PROFILE_HOOK_LOGS.incrementAndGet();
            if (count <= 32) {
                LOGGER.info(
                        "REALSCALE_LOSTCITIES_PROFILE_HOOK count={} dimension={} dimensionType={} worldGenRegion={} realScaleOverworld={} lostCitiesLoaded={}",
                        count, dimension, dimensionType, worldGenRegion, realScaleOverworld, lostCitiesLoaded);
            }
        }

        if (worldGenRegion && realScaleOverworld && lostCitiesLoaded) {
            ACTIVE_REAL_SCALE_OVERWORLD.set(world.getLevel());
        }
    }

    /**
     * Replaces only LostCityFeature's profile lookup for the active RealScale
     * Overworld call. Other dimensions delegate to Lost Cities' original Config
     * method. This keeps the integration local and avoids global profile-cache
     * mutations or cross-world leakage.
     */
    public static String profileForDimension(ResourceKey<Level> dimension) {
        ServerLevel level = ACTIVE_REAL_SCALE_OVERWORLD.get();
        if (level == null || !Level.OVERWORLD.equals(dimension)) {
            return readProfileForDimension(dimension);
        }

        synchronized (PROFILE_BY_LEVEL) {
            String cached = PROFILE_BY_LEVEL.get(level);
            if (cached != null) {
                return cached;
            }

            try {
                String configuredOverworldProfile = readProfileForDimension(Level.OVERWORLD);
                String lostCitiesProfile = readProfileForDimension(lostCitiesDimension());
                boolean surfaceProfile = isSurfaceProfile(lostCitiesProfile);
                String selected = resolveProfile(
                        configuredOverworldProfile, lostCitiesProfile, surfaceProfile);
                PROFILE_BY_LEVEL.put(level, selected);

                LOGGER.info(
                        "Using Lost Cities profile '{}' for RealScale minecraft:overworld world generation. "
                                + "The separate lostcities:lostcity dimension is unchanged.",
                        selected);
                return selected;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                LOGGER.error(
                        "Could not resolve a Lost Cities profile for the RealScale Overworld; "
                                + "falling back to the standard surface-city profile.",
                        exception);
                PROFILE_BY_LEVEL.put(level, DEFAULT_PROFILE);
                return DEFAULT_PROFILE;
            }
        }
    }

    public static void endProfileResolution() {
        ACTIVE_REAL_SCALE_OVERWORLD.remove();
    }

    /**
     * A valid explicit Overworld profile wins. Otherwise inherit the profile
     * assigned to lostcities:lostcity only when it is a normal surface profile.
     * Dimension-specific landscapes such as spheres, caverns, space, and floating
     * islands are not suitable for a RealScale surface world, so those fall back
     * to Lost Cities' standard surface-city profile.
     */
    static String resolveProfile(
            String overworldProfile, String lostCitiesProfile, boolean lostCitiesProfileIsSurface) {
        if (hasText(overworldProfile)) {
            return overworldProfile;
        }
        if (hasText(lostCitiesProfile) && lostCitiesProfileIsSurface) {
            return lostCitiesProfile;
        }
        return DEFAULT_PROFILE;
    }

    public static boolean isRealScaleOverworld(WorldGenLevel world) {
        if (world == null) {
            return false;
        }

        ServerLevel level = world.getLevel();
        if (!Level.OVERWORLD.equals(level.dimension())) {
            return false;
        }

        return level.dimensionTypeRegistration().unwrapKey()
                .map(key -> "realscale".equals(key.location().getNamespace()))
                .orElse(false);
    }

    private static ResourceKey<Level> lostCitiesDimension() {
        // Create this key lazily after Minecraft's registry bootstrap.
        return ResourceKey.create(
                Registries.DIMENSION, new ResourceLocation("lostcities", "lostcity"));
    }

    private static boolean isSurfaceProfile(String profileName) throws ReflectiveOperationException {
        if (!hasText(profileName)) {
            return false;
        }

        ClassLoader loader = LostCitiesOverworldCompat.class.getClassLoader();
        Class<?> profileSetup = Class.forName("mcjty.lostcities.config.ProfileSetup", true, loader);
        Field profilesField = profileSetup.getField("STANDARD_PROFILES");
        Object value = profilesField.get(null);
        if (!(value instanceof Map<?, ?> profiles)) {
            return false;
        }

        Object profile = profiles.get(profileName);
        if (profile == null) {
            return false;
        }

        Method isDefault = profile.getClass().getMethod("isDefault");
        return Boolean.TRUE.equals(isDefault.invoke(profile));
    }

    private static String readProfileForDimension(ResourceKey<Level> dimension) {
        try {
            ClassLoader loader = LostCitiesOverworldCompat.class.getClassLoader();
            Class<?> configClass = Class.forName("mcjty.lostcities.setup.Config", true, loader);
            Method getProfile = configClass.getMethod("getProfileForDimension", ResourceKey.class);
            Object value = getProfile.invoke(null, dimension);
            return value instanceof String profile ? profile : null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            throw new IllegalStateException(
                    "Unable to read Lost Cities profile for " + dimension.location(), exception);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
