package org.realscale.neoforge.compat.lostcities;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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
    private static final String DEFAULT_PROFILE = "biosphere";
    private static final Set<ServerLevel> INITIALIZED = Collections.newSetFromMap(new WeakHashMap<>());

    private LostCitiesOverworldCompat() {
    }

    /**
     * Called at the head of LostCityFeature.getDimensionInfo, before Lost Cities
     * checks its dimension/profile map. Registering here avoids server lifecycle
     * ordering races and runs before the first Lost Cities feature placement.
     */
    public static void ensureOverworldProfile(WorldGenLevel world) {
        if (!isRealScaleOverworld(world) || !ModList.get().isLoaded("lostcities")) {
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
                String profile = resolveProfile(currentOverworldProfile, lostCitiesProfile);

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
     * already assigned to lostcities:lostcity; use the stock profile only as a
     * last-resort fallback when the pack has no valid Lost Cities profile mapping.
     */
    static String resolveProfile(String overworldProfile, String lostCitiesProfile) {
        if (hasText(overworldProfile)) {
            return overworldProfile;
        }
        if (hasText(lostCitiesProfile)) {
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
