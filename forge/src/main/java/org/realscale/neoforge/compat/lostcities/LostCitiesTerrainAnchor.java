package org.realscale.neoforge.compat.lostcities;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.WorldGenLevel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Runtime bridge to Lost Cities without a hard dependency on its classes.
 *
 * Lost Cities computes cityGroundY as groundLevel + cityLevel * 6. Its stock
 * profile groundLevel is a fixed world-space datum (commonly Y=71). On a
 * RealScale world this can make the city terrain pass flatten an entire
 * mountain down to the stock datum. We move the profile datum so that the
 * resulting city ground is anchored to Lost Cities' own cached terrain sample.
 *
 * All access is reflective so RealScale remains loadable without Lost Cities.
 * Any unsupported API shape safely falls back to unmodified Lost Cities.
 */
public final class LostCitiesTerrainAnchor {
    private static final Logger LOGGER = LogManager.getLogger("RealScale/LostCitiesCompat");
    private static final AtomicInteger TEST_ANCHOR_LOGS = new AtomicInteger();
    private static final AtomicInteger TEST_CITY_CHUNK_LOGS = new AtomicInteger();
    private static final AtomicInteger TEST_BUILDING_CHUNK_LOGS = new AtomicInteger();
    private static final int LOST_CITIES_FLOOR_HEIGHT = 6;
    private static final int MAX_MULTI_BUILDING_CHUNKS = 64;
    private static final ThreadLocal<Integer> BRIDGE_GROUND_LEVEL = new ThreadLocal<>();
    private static final ThreadLocal<Integer> CONDITION_GROUND_LEVEL = new ThreadLocal<>();

    private LostCitiesTerrainAnchor() {
    }

    /**
     * Called from the BuildingInfo constructor immediately after waterLevel is
     * assigned and before floor/cellar height checks are performed.
     */
    public static void apply(Object buildingInfo) {
        if (buildingInfo == null) {
            return;
        }

        try {
            Class<?> type = buildingInfo.getClass();
            Object provider = readField(type, buildingInfo, "provider");
            Object worldObject = invoke(provider, "getWorld");
            if (provider == null || !(worldObject instanceof WorldGenLevel world)
                    || !isRealScaleOverworld(world)) {
                return;
            }

            Object coord = readField(type, buildingInfo, "coord");
            Object multiPos = readField(type, buildingInfo, "multiBuildingPos");
            int cityLevel = readIntField(type, buildingInfo, "cityLevel");

            Integer surfaceY = sampleBuildingSurface(provider, coord, multiPos);
            if (surfaceY == null) {
                return;
            }

            int minBuildHeight = world.getMinBuildHeight();
            int maxBuildHeight = world.getMaxBuildHeight();
            if (surfaceY <= minBuildHeight || surfaceY >= maxBuildHeight) {
                return;
            }

            int anchoredGroundLevel = computeGroundLevel(surfaceY, cityLevel);
            Field groundLevel = findField(type, "groundLevel");
            groundLevel.setInt(buildingInfo, anchoredGroundLevel);

            // Lost Cities normally takes this from the selected profile. The
            // RealScale Overworld must instead use the active generator's sea
            // level so coastlines and city water handling share one datum.
            Field waterLevel = findField(type, "waterLevel");
            waterLevel.setInt(buildingInfo, world.getLevel().getSeaLevel());

            if (Boolean.getBoolean("realscale.lostcities.test")
                    && TEST_ANCHOR_LOGS.incrementAndGet() <= 64) {
                LOGGER.info(
                        "REALSCALE_LOSTCITIES_TERRAIN_ANCHOR surfaceY={} cityGroundY={} cityLevel={} seaLevel={}",
                        surfaceY, anchoredGroundLevel + cityLevel * LOST_CITIES_FLOOR_HEIGHT,
                        cityLevel, world.getLevel().getSeaLevel());
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Optional compatibility must never prevent a world from loading.
            // A failed bridge leaves the original Lost Cities profile untouched.
        }
    }

    /**
     * CI-only probe called at the head of LostCityTerrainFeature.doCityChunk.
     * It is inert in normal play unless the explicit test JVM property is set.
     */
    public static void recordCityChunk(Object buildingInfo) {
        if (!Boolean.getBoolean("realscale.lostcities.test") || buildingInfo == null) {
            return;
        }
        try {
            Class<?> type = buildingInfo.getClass();
            Object provider = readField(type, buildingInfo, "provider");
            Object worldObject = invoke(provider, "getWorld");
            if (!(worldObject instanceof WorldGenLevel world) || !isRealScaleOverworld(world)) {
                return;
            }

            boolean isCity = Boolean.TRUE.equals(readField(type, buildingInfo, "isCity"));
            boolean hasBuilding = Boolean.TRUE.equals(readField(type, buildingInfo, "hasBuilding"));
            int groundLevel = readIntField(type, buildingInfo, "groundLevel");
            int cityLevel = readIntField(type, buildingInfo, "cityLevel");
            int cityGroundY = groundLevel + cityLevel * LOST_CITIES_FLOOR_HEIGHT;

            int count = TEST_CITY_CHUNK_LOGS.incrementAndGet();
            if (count <= 64) {
                LOGGER.info(
                        "REALSCALE_LOSTCITIES_CITY_CHUNK count={} isCity={} hasBuilding={} cityGroundY={}",
                        count, isCity, hasBuilding, cityGroundY);
            }
            if (hasBuilding && TEST_BUILDING_CHUNK_LOGS.incrementAndGet() <= 32) {
                LOGGER.info(
                        "REALSCALE_LOSTCITIES_BUILDING_CHUNK isCity={} cityGroundY={}",
                        isCity, cityGroundY);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            LOGGER.warn("REALSCALE_LOSTCITIES_CITY_PROBE_FAILED", exception);
        }
    }

    /**
     * Keeps Lost Cities' six-block city-level convention while moving its
     * profile datum so cityGroundY lands exactly on the sampled terrain.
     */
    static int computeGroundLevel(int surfaceY, int cityLevel) {
        return surfaceY - cityLevel * LOST_CITIES_FLOOR_HEIGHT;
    }

    private static boolean isRealScaleOverworld(WorldGenLevel world) {
        return LostCitiesOverworldCompat.isRealScaleOverworld(world);
    }

    /**
     * Bridges has a few direct profile.GROUNDLEVEL reads rather than using
     * BuildingInfo. Scope those reads to the current bridge generation call.
     */
    public static void beginBridge(Object buildingInfo) {
        BRIDGE_GROUND_LEVEL.remove();
        if (buildingInfo == null) {
            return;
        }
        try {
            Class<?> type = buildingInfo.getClass();
            Object provider = readField(type, buildingInfo, "provider");
            if (provider == null) {
                return;
            }
            Object worldObject = invoke(provider, "getWorld");
            if (!(worldObject instanceof WorldGenLevel world) || !isRealScaleOverworld(world)) {
                return;
            }
            int groundLevel = readIntField(type, buildingInfo, "groundLevel");
            int cityLevel = readIntField(type, buildingInfo, "cityLevel");
            BRIDGE_GROUND_LEVEL.set(groundLevel + cityLevel * LOST_CITIES_FLOOR_HEIGHT);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            BRIDGE_GROUND_LEVEL.remove();
        }
    }

    /**
     * Returns the anchored city ground for RealScale, otherwise the original
     * profile datum. The fallback preserves vanilla Lost Cities worlds.
     */
    public static int bridgeGroundLevel(Object profile) {
        Integer anchored = BRIDGE_GROUND_LEVEL.get();
        if (anchored != null) {
            return anchored;
        }
        try {
            return readIntField(profile.getClass(), profile, "GROUNDLEVEL");
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to read Lost Cities profile ground level", exception);
        }
    }

    /**
     * Lost Cities 7.4.11 uses BuildingInfo.groundLevel once in bridge support
     * height checks. For RealScale, the support must reach the actual city
     * ground (groundLevel + cityLevel * 6); for other worlds preserve the
     * original base datum exactly.
     */
    public static int bridgeSupportGroundLevel(Object buildingInfo) {
        Integer anchored = BRIDGE_GROUND_LEVEL.get();
        if (anchored != null) {
            return anchored;
        }
        try {
            return readIntField(buildingInfo.getClass(), buildingInfo, "groundLevel");
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to read Lost Cities building ground level", exception);
        }
    }

    /**
     * Loot and spawner condition evaluation compares block Y against the
     * profile's global ground datum. On a RealScale surface, use the current
     * BuildingInfo base datum so floor conditions remain relative to the local
     * city ground. The redirect falls back to the original profile value in
     * every non-RealScale dimension.
     */
    public static void beginConditionGround(Object buildingInfo) {
        CONDITION_GROUND_LEVEL.remove();
        if (buildingInfo == null) {
            return;
        }
        try {
            Class<?> type = buildingInfo.getClass();
            Object provider = readField(type, buildingInfo, "provider");
            if (provider == null) {
                return;
            }
            Object worldObject = invoke(provider, "getWorld");
            if (!(worldObject instanceof WorldGenLevel world) || !isRealScaleOverworld(world)) {
                return;
            }
            CONDITION_GROUND_LEVEL.set(readIntField(type, buildingInfo, "groundLevel"));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            CONDITION_GROUND_LEVEL.remove();
        }
    }

    public static int conditionGroundLevel(Object profile) {
        Integer anchored = CONDITION_GROUND_LEVEL.get();
        if (anchored != null) {
            return anchored;
        }
        try {
            return readIntField(profile.getClass(), profile, "GROUNDLEVEL");
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to read Lost Cities profile ground level", exception);
        }
    }

    public static void endConditionGround() {
        CONDITION_GROUND_LEVEL.remove();
    }

    public static void endBridge() {
        BRIDGE_GROUND_LEVEL.remove();
    }

    private static Integer sampleBuildingSurface(Object provider, Object coord, Object multiPos)
            throws ReflectiveOperationException {
        boolean isMulti = Boolean.TRUE.equals(invoke(multiPos, "isMulti"));
        if (!isMulti) {
            return sampleSurface(provider, coord);
        }

        int offsetX = ((Number) invoke(multiPos, "x")).intValue();
        int offsetZ = ((Number) invoke(multiPos, "z")).intValue();
        int width = ((Number) invoke(multiPos, "w")).intValue();
        int depth = ((Number) invoke(multiPos, "h")).intValue();
        if (width <= 0 || depth <= 0 || (long) width * depth > MAX_MULTI_BUILDING_CHUNKS) {
            return sampleSurface(provider, invoke(coord, "offset", -offsetX, -offsetZ));
        }

        Object topLeft = invoke(coord, "offset", -offsetX, -offsetZ);
        long sum = 0L;
        int samples = 0;
        for (int dx = 0; dx < width; dx++) {
            for (int dz = 0; dz < depth; dz++) {
                Object sampleCoord = invoke(topLeft, "offset", dx, dz);
                Integer height = sampleSurface(provider, sampleCoord);
                if (height == null) {
                    return null;
                }
                sum += height;
                samples++;
            }
        }
        return samples == 0 ? null : (int) Math.round((double) sum / samples);
    }

    private static Integer sampleSurface(Object provider, Object coord)
            throws ReflectiveOperationException {
        Object heightmap = invoke(provider, "getHeightmap", coord);
        Object height = invoke(heightmap, "getHeight");
        return height instanceof Number number ? number.intValue() : null;
    }

    private static Object readField(Class<?> type, Object instance, String name)
            throws ReflectiveOperationException {
        return findField(type, name).get(instance);
    }

    private static int readIntField(Class<?> type, Object instance, String name)
            throws ReflectiveOperationException {
        return findField(type, name).getInt(instance);
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                if (!field.trySetAccessible()) {
                    throw new NoSuchFieldException("Field is not accessible: " + name);
                }
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    private static Object invoke(Object receiver, String name, Object... arguments)
            throws ReflectiveOperationException {
        if (receiver == null) {
            throw new NoSuchMethodException("Cannot call " + name + " on null");
        }
        for (Method method : receiver.getClass().getMethods()) {
            if (matches(method, name, arguments)) {
                return invokeMethod(receiver, method, arguments);
            }
        }
        Class<?> current = receiver.getClass();
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (matches(method, name, arguments)) {
                    return invokeMethod(receiver, method, arguments);
                }
            }
            current = current.getSuperclass();
        }
        throw new NoSuchMethodException(receiver.getClass().getName() + "." + name);
    }

    private static boolean matches(Method method, String name, Object[] arguments) {
        if (!method.getName().equals(name) || method.getParameterCount() != arguments.length) {
            return false;
        }
        Class<?>[] parameters = method.getParameterTypes();
        for (int i = 0; i < parameters.length; i++) {
            if (arguments[i] == null) {
                if (parameters[i].isPrimitive()) {
                    return false;
                }
            } else if (!wrap(parameters[i]).isAssignableFrom(arguments[i].getClass())) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == int.class) return Integer.class;
        if (type == boolean.class) return Boolean.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == float.class) return Float.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private static Object invokeMethod(Object receiver, Method method, Object... arguments)
            throws ReflectiveOperationException {
        if (!method.trySetAccessible()) {
            throw new IllegalAccessException("Method is not accessible: " + method.getName());
        }
        try {
            return method.invoke(receiver, arguments);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new ReflectiveOperationException(cause);
        }
    }
}
