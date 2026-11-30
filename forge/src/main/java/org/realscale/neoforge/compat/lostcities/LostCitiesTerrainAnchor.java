package org.realscale.neoforge.compat.lostcities;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;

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
    private static final int LOST_CITIES_FLOOR_HEIGHT = 6;
    private static final int MAX_MULTI_BUILDING_CHUNKS = 64;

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
            Object world = invoke(provider, "getWorld");
            if (provider == null || world == null || !isRealScaleOverworld(world)) {
                return;
            }

            Object coord = readField(type, buildingInfo, "coord");
            Object multiPos = readField(type, buildingInfo, "multiBuildingPos");
            int cityLevel = readIntField(type, buildingInfo, "cityLevel");

            Integer surfaceY = sampleBuildingSurface(provider, coord, multiPos);
            if (surfaceY == null) {
                return;
            }

            int minBuildHeight = ((Number) invoke(world, "getMinBuildHeight")).intValue();
            int maxBuildHeight = ((Number) invoke(world, "getMaxBuildHeight")).intValue();
            if (surfaceY <= minBuildHeight || surfaceY >= maxBuildHeight) {
                return;
            }

            int anchoredGroundLevel = computeGroundLevel(surfaceY, cityLevel);
            Field groundLevel = findField(type, "groundLevel");
            groundLevel.setInt(buildingInfo, anchoredGroundLevel);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Optional compatibility must never prevent a world from loading.
            // A failed bridge leaves the original Lost Cities profile untouched.
        }
    }

    /**
     * Keeps Lost Cities' six-block city-level convention while moving its
     * profile datum so cityGroundY lands exactly on the sampled terrain.
     */
    static int computeGroundLevel(int surfaceY, int cityLevel) {
        return surfaceY - cityLevel * LOST_CITIES_FLOOR_HEIGHT;
    }

    private static boolean isRealScaleOverworld(Object world) throws ReflectiveOperationException {
        Object dimensionKey = invoke(world, "dimension");
        Object dimensionLocation = invoke(dimensionKey, "location");
        if (!"overworld".equals(invoke(dimensionLocation, "getPath"))) {
            return false;
        }

        Object level = invoke(world, "getLevel");

        // RealScale world presets use a realscale:* DimensionType. Prefer that
        // stable world-preset identity over testing only whether the mod is loaded.
        try {
            Object dimensionTypeHolder = invoke(level, "dimensionTypeRegistration");
            if (hasNamespace(dimensionTypeHolder, "realscale")) {
                return true;
            }
        } catch (ReflectiveOperationException ignored) {
            // Some WorldGenLevel implementations do not expose the holder.
        }

        // Fallback for saved worlds whose dimension type holder has no registry
        // key: inspect the active NoiseBasedChunkGenerator settings holder.
        Object chunkSource = invoke(level, "getChunkSource");
        Object generator = invoke(chunkSource, "getGenerator");
        for (Method method : generator.getClass().getMethods()) {
            if (method.getParameterCount() == 0
                    && method.getName().toLowerCase().contains("setting")) {
                try {
                    Object holder = invokeMethod(generator, method);
                    if (holder != null && hasNamespace(holder, "realscale")) {
                        return true;
                    }
                } catch (ReflectiveOperationException ignored) {
                    // Try the next settings accessor, if present.
                }
            }
        }
        return false;
    }

    private static boolean hasNamespace(Object holder, String namespace)
            throws ReflectiveOperationException {
        Object unwrapped = invoke(holder, "unwrapKey");
        if (!(unwrapped instanceof Optional<?> optional) || optional.isEmpty()) {
            return false;
        }
        Object key = optional.get();
        Object location = invoke(key, "location");
        return namespace.equals(invoke(location, "getNamespace"));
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
