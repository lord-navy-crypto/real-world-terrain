package org.realscale.research.cubic;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Objects;

/**
 * Optional research adapter: primitive long keys where checked packing fits,
 * full CubeKey fallback elsewhere. Single dimension, owner-thread only.
 * Not used by CubeScheduler or the Minecraft mod yet.
 */
public final class FastutilCubeIndex<V> {
    private final String dimension;
    private final Long2ObjectOpenHashMap<V> packed=new Long2ObjectOpenHashMap<>();
    private final HashMap<CubeKey,V> fallback=new HashMap<>();
    public FastutilCubeIndex(String dimension){this.dimension=new CubeKey(dimension,0,0,0).dimension();}
    private void validate(CubeKey k) {
        if(!dimension.equals(k.dimension()))throw new IllegalArgumentException("wrong dimension");
    }
    public V put(CubeKey k,V value) {
        validate(k);Objects.requireNonNull(value);
        var p=PackedCubeIndex.tryPack(k);
        return p.isPresent()?packed.put(p.getAsLong(),value):fallback.put(k,value);
    }
    public V get(CubeKey k) {
        validate(k);var p=PackedCubeIndex.tryPack(k);
        return p.isPresent()?packed.get(p.getAsLong()):fallback.get(k);
    }
    public V remove(CubeKey k) {
        validate(k);var p=PackedCubeIndex.tryPack(k);
        return p.isPresent()?packed.remove(p.getAsLong()):fallback.remove(k);
    }
    public int size(){return Math.addExact(packed.size(),fallback.size());}
    public int fallbackSize(){return fallback.size();}
}
