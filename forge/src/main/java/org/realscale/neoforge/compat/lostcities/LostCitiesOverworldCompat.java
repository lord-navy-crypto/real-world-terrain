package org.realscale.neoforge.compat.lostcities;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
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
 * Enables Lost Cities' existing biome feature in a RealScale Overworld without
 * changing the separate lostcities:lostcity dimension or hard-linking its API.
 *
 * Lost Cities 1.20-7.4.11 already adds its feature to overworld biomes, but its
 * default dimension/profile map only enables that feature in lostcities:lostcity
 * and lostworlds:abyss. This bridge registers the same profile for minecraft:overworld
 * only when that Overworld uses a RealScale dimension type.
 */
public final class LostCitiesOverworldCompat {
    private static final Logger LOGGER = LogManager.getLogger("RealScale/LostCitiesCompat");
    private static final String DEFAULT_PROFILE = "default";
    private static final Set<ServerLevel> INITIALIZED = Collections.newSetFromMap(new WeakHashMap<>());

    private LostCitiesOverworldCompat() {
    }

    /**
     * Called at the head of LostCityFeature.getDimensionInfo, before Lost Cities
     * checks its dimension/profile map. Registering here avoids server lifecycle
     * ordering races and runs before the first Lost Cities feature placement.
     */
    public static void ensureOverworldProfile(WorldGenLevel world) {
        // LostCityFeature.getDimensionInfo is also called during spawn-point
        // selection with a ServerLevel. Only activate while an actual chunk
        // feature is being generated inside a WorldGenRegion.
        if (!(world instanceof WorldGenRegion)
                || !isRealScaleOverworld(world)
                || !ModList.get().isLoaded("lostcities")) {
            return;
        }

        ServerLevel level = world.getLevel();
        synchronized (INITIALIZED) {
            if (!INITIALIZED.add(level)) {
                return;
            }

            try {
                String currentOverworldProfile = getProfileForDimension(Level.OVERWORLD);
                String lostCitiesProfile = getProfileForDimension(lostCitiesDimension());
                boolean lostCitiesProfileIsSurface = isSurfaceProfile(lostCitiesProfile);
                String profile = resolveProfile(
                        currentOverworldProfile, lostCitiesProfile, lostCitiesProfileIsSurface);

                registerDimension(Level.OVERWORLD, profile);

                String activeProfile = getProfileForDimension(Level.OVERWORLD);
                if (!hasText(activeProfile)) {
                    throw new IllegalStateException(
                            "Lost Cities did not resolve a valid profile for minecraft:overworld");
                }

                LOGGER.info(
                        "Enabled Lost Cities profile '{}' in the RealScale Overworld. "
                                + "The separate lostcities:lostcity dimension is unchanged.",
                        activeProfile);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
                LOGGER.error(
                        "Could not enable Lost Cities in the RealScale Overworld. "
                                + "Other dimensions and the original Lost Cities profile remain unchanged.",
                        exception);
            }
        }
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
        // Create this key lazily after Minecraft's registry bootstrap. The
        // profile-selection unit tests intentionally run without registry setup.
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

    private static String getProfileForDimension(ResourceKey<Level> dimension)
            throws ReflectiveOperationException {
        ClassLoader loader = LostCitiesOverworldCompat.class.getClassLoader();
        Class<?> configClass = Class.forName("mcjty.lostcities.setup.Config", true, loader);
        Method getProfile = configClass.getMethod("getProfileForDimension", ResourceKey.class);
        Object value = getProfile.invoke(null, dimension);
        return value instanceof String profile ? profile : null;
    }

    private static void registerDimension(ResourceKey<Level> dimension, String profile)
            throws ReflectiveOperationException {
        ClassLoader loader = LostCitiesOverworldCompat.class.getClassLoader();
        Class<?> lostCitiesClass = Class.forName("mcjty.lostcities.LostCities", true, loader);
        Field apiField = lostCitiesClass.getField("lostCitiesImp");
        Object api = apiField.get(null);
        if (api == null) {
            throw new IllegalStateException("Lost Cities API instance is not initialized");
        }

        Method register = api.getClass().getMethod("registerDimension", ResourceKey.class, String.class);
        register.invoke(api, dimension, profile);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
