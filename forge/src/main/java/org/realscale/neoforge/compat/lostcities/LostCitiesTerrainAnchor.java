package org.realscale.neoforge.compat.lostcities;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.WorldGenLevel;
import org.realscale.neoforge.RealScaleTerrainAuthority;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Runtime bridge to Lost Cities without a hard dependency on its classes.
 *
 * Lost Cities computes cityGroundY as groundLevel + cityLevel * 6. Its stock
 * profile groundLevel is a fixed world-space datum (commonly Y=71). On a
 * RealScale world this can make the city terrain pass flatten an entire
 * mountain down to the stock datum. We move the profile datum so that the
 * resulting city ground is anchored to RealScale's live seed-bound generator.
 *
 * All access is reflective so RealScale remains loadable without Lost Cities.
 * A recognized RealScale Overworld never falls back to a Lost Cities profile datum.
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
    private static final ThreadLocal<Boolean> STRUCTURE_ONLY_CITY_CHUNK = new ThreadLocal<>();
    private static final AtomicInteger TEST_CITY_LEVELING_SKIPS = new AtomicInteger();
    private static final AtomicInteger TEST_OUTSIDE_SHAPING_SKIPS = new AtomicInteger();
    private static final AtomicInteger TEST_BASE_WRITE_SKIPS = new AtomicInteger();

    private LostCitiesTerrainAnchor() {
    }

    /**
     * Called by a redirect on BuildingInfo's groundLevel PUTFIELD in its
     * constructor. The original assignment is replaced, so this method always
     * writes either the terrain-anchored value or the original profile value.
     */
    public static void setGroundLevel(Object buildingInfo, int originalGroundLevel) {
        if (buildingInfo == null) {
            return;
        }

        int resolvedGroundLevel = originalGroundLevel;
        boolean authoritativeOverworld = false;
        Class<?> type = buildingInfo.getClass();
        try {
            Object provider = readField(type, buildingInfo, "provider");
            Object worldObject = invoke(provider, "getWorld");
            if (provider != null && worldObject instanceof WorldGenLevel world
                    && isRealScaleOverworld(world)) {
                authoritativeOverworld = true;
                Object coord = readField(type, buildingInfo, "coord");
                Object multiPos = readField(type, buildingInfo, "multiBuildingPos");
                int cityLevel = readIntField(type, buildingInfo, "cityLevel");
                Integer surfaceY = sampleBuildingSurface(world, coord, multiPos);

                if (surfaceY == null || surfaceY < world.getMinBuildHeight()
                        || surfaceY >= world.getMaxBuildHeight()) {
                    throw new IllegalStateException("REALSCALE_TERRAIN_AUTHORITY_FAILED: invalid city anchor");
                }
                {
                    resolvedGroundLevel = computeGroundLevel(surfaceY, cityLevel);
                    if (Boolean.getBoolean("realscale.lostcities.test")
                            && TEST_ANCHOR_LOGS.incrementAndGet() <= 64) {
                        LOGGER.info(
                                "REALSCALE_LOSTCITIES_TERRAIN_ANCHOR surfaceY={} cityGroundY={} cityLevel={} source=RealScaleTerrainAuthority",
                                surfaceY, resolvedGroundLevel + cityLevel * LOST_CITIES_FLOOR_HEIGHT,
                                cityLevel);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (authoritativeOverworld) {
                throw new IllegalStateException("REALSCALE_TERRAIN_AUTHORITY_FAILED: refusing Lost Cities height fallback", exception);
            }
            LOGGER.warn("Could not resolve non-RealScale Lost Cities ground level", exception);
        }

        try {
            findField(type, "groundLevel").setInt(buildingInfo, resolvedGroundLevel);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to set Lost Cities BuildingInfo.groundLevel", exception);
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
     * Starts the per-city-chunk terrain-preservation scope. Lost Cities still
     * generates buildings, streets, decorations, and bridges inside the city
     * footprint, but its broad terrain rewrite operations are disabled.
     */
    public static void beginStructureOnlyCityChunk(Object buildingInfo) {
        STRUCTURE_ONLY_CITY_CHUNK.remove();
        if (buildingInfo == null || !LostCitiesCompatibilityConfig.isStructureOnlyModeEnabled()) {
            return;
        }
        if (isRealScaleBuildingInfo(buildingInfo)) {
            STRUCTURE_ONLY_CITY_CHUNK.set(Boolean.TRUE);
            logTestMarker(
                    TEST_CITY_LEVELING_SKIPS,
                    "REALSCALE_LOSTCITIES_STRUCTURE_ONLY_ENABLED");
        }
    }

    public static void endStructureOnlyCityChunk() {
        STRUCTURE_ONLY_CITY_CHUNK.remove();
    }

    public static boolean isStructureOnlyCityChunk() {
        return Boolean.TRUE.equals(STRUCTURE_ONLY_CITY_CHUNK.get());
    }

    public static boolean skipCitySurfaceLeveling() {
        if (!isStructureOnlyCityChunk()) {
            return false;
        }
        logTestMarker(
                TEST_CITY_LEVELING_SKIPS,
                "REALSCALE_LOSTCITIES_CITY_SURFACE_LEVELING_SKIPPED");
        return true;
    }

    public static int moveDownForCityChunk(
            Object feature, int x, int z, int height, int maxBuildLimit) {
        if (skipCitySurfaceLeveling()) {
            // A non-sentinel result prevents Lost Cities from calling moveUp.
            return 0;
        }
        return ((Number) invokeUnchecked(
                feature, "moveDown", x, z, height, maxBuildLimit)).intValue();
    }

    public static int moveUpForCityChunk(
            Object feature, int x, int z, int height, boolean doWater) {
        if (skipCitySurfaceLeveling()) {
            return 0;
        }
        return ((Number) invokeUnchecked(feature, "moveUp", x, z, height, doWater)).intValue();
    }

    /**
     * The two setBlockRange calls in doCityChunk rewrite the bottom bedrock
     * layer and may fill a profile-wide high-water column. Preserve the blocks
     * produced by RealScale instead; keep the original Lost Cities behavior in
     * every other dimension or when structure-only mode is disabled.
     */
    public static void setBlockRangeForCityChunk(
            Object driver, int x, int y, int z, int y2, Object state) {
        if (isStructureOnlyCityChunk()) {
            logTestMarker(
                    TEST_BASE_WRITE_SKIPS,
                    "REALSCALE_LOSTCITIES_BASE_TERRAIN_WRITE_SKIPPED");
            return;
        }
        invokeUnchecked(driver, "setBlockRange", x, y, z, y2, state);
    }

    /**
     * Skip Lost Cities' outside-chunk terrain blending for RealScale. This is
     * the pass that otherwise reshapes the natural terrain around city edges.
     */
    public static void correctTerrainShapeIfAllowed(
            Object lostCityTerrainFeature, Object level, Object coord, Object heightmap) {
        if (isStructureOnlyTerrainFeature(lostCityTerrainFeature)) {
            logTestMarker(
                    TEST_OUTSIDE_SHAPING_SKIPS,
                    "REALSCALE_LOSTCITIES_OUTSIDE_TERRAIN_SHAPING_SKIPPED");
            return;
        }
        invokeUnchecked(lostCityTerrainFeature, "correctTerrainShape", level, coord, heightmap);
    }

    private static boolean isRealScaleBuildingInfo(Object buildingInfo) {
        try {
            Object provider = readField(buildingInfo.getClass(), buildingInfo, "provider");
            Object worldObject = invoke(provider, "getWorld");
            return worldObject instanceof WorldGenLevel world && isRealScaleOverworld(world);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            LOGGER.warn("Could not identify the world for Lost Cities BuildingInfo", exception);
            return false;
        }
    }

    private static boolean isStructureOnlyTerrainFeature(Object lostCityTerrainFeature) {
        if (!LostCitiesCompatibilityConfig.isStructureOnlyModeEnabled()
                || lostCityTerrainFeature == null) {
            return false;
        }
        try {
            Object provider = readField(
                    lostCityTerrainFeature.getClass(), lostCityTerrainFeature, "provider");
            Object worldObject = invoke(provider, "getWorld");
            return worldObject instanceof WorldGenLevel world && isRealScaleOverworld(world);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            LOGGER.warn("Could not identify Lost Cities terrain feature world; preserving original behavior",
                    exception);
            return false;
        }
    }

    private static Object invokeUnchecked(Object receiver, String method, Object... arguments) {
        try {
            return invoke(receiver, method, arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(
                    "Unable to invoke Lost Cities method " + method, exception);
        }
    }

    private static void logTestMarker(AtomicInteger counter, String marker) {
        if (Boolean.getBoolean("realscale.lostcities.test")) {
            int count = counter.incrementAndGet();
            if (count <= 64) {
                LOGGER.info("{} count={}", marker, count);
            }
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

    private static Integer sampleBuildingSurface(WorldGenLevel world, Object coord, Object multiPos)
            throws ReflectiveOperationException {
        boolean isMulti = Boolean.TRUE.equals(invoke(multiPos, "isMulti"));
        if (!isMulti) {
            return sampleSurface(world, coord);
        }

        int offsetX = ((Number) invoke(multiPos, "x")).intValue();
        int offsetZ = ((Number) invoke(multiPos, "z")).intValue();
        int width = ((Number) invoke(multiPos, "w")).intValue();
        int depth = ((Number) invoke(multiPos, "h")).intValue();
        if (width <= 0 || depth <= 0 || (long) width * depth > MAX_MULTI_BUILDING_CHUNKS) {
            return sampleSurface(world, invoke(coord, "offset", -offsetX, -offsetZ));
        }

        Object topLeft = invoke(coord, "offset", -offsetX, -offsetZ);
        long sum = 0L;
        int samples = 0;
        for (int dx = 0; dx < width; dx++) {
            for (int dz = 0; dz < depth; dz++) {
                Object sampleCoord = invoke(topLeft, "offset", dx, dz);
                Integer height = sampleSurface(world, sampleCoord);
                if (height == null) {
                    return null;
                }
                sum += height;
                samples++;
            }
        }
        return samples == 0 ? null : (int) Math.round((double) sum / samples);
    }

    private static Integer sampleSurface(WorldGenLevel world, Object coord)
            throws ReflectiveOperationException {
        int chunkX = ((Number) invoke(coord, "chunkX")).intValue();
        int chunkZ = ((Number) invoke(coord, "chunkZ")).intValue();
        return RealScaleTerrainAuthority.surfaceY(world.getLevel(), chunkX * 16 + 8, chunkZ * 16 + 8);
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
