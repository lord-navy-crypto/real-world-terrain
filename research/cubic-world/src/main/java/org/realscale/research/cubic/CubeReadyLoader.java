package org.realscale.research.cubic;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Read-through for final published synthetic cube payloads. A persisted cube
 * bypasses generation completely. Bounded stripe locks deduplicate same-key
 * misses within this instance. Run off-thread; supplier may NOT recurse into
 * this loader or block on an executor occupied by this load.
 * Never use edited final data as pristine feature/lighting dependencies.
 */
public final class CubeReadyLoader {
    private final CubePersistence persistence;
    private final Object[] stripes=new Object[64];
    public CubeReadyLoader(CubePersistence persistence){
        this.persistence=Objects.requireNonNull(persistence);
        for(int i=0;i<stripes.length;i++)stripes[i]=new Object();
    }
    public CubePersistence.Saved loadOrGenerate(CubeKey key,Supplier<CubeData> generate)throws IOException {
        Objects.requireNonNull(key);Objects.requireNonNull(generate);
        var existing=persistence.read(key);
        if(existing.isPresent())return existing.get();
        synchronized(stripes[key.hashCode()&(stripes.length-1)]) {
            existing=persistence.read(key);
            if(existing.isPresent())return existing.get();
            return persistence.writeGenerated(key,Objects.requireNonNull(generate.get()));
        }
    }
}
