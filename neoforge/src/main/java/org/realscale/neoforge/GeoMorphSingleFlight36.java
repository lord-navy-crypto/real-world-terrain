package org.realscale.neoforge;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Exact per-engine, bounded completed LRU with per-key in-flight de-duplication.
 * No global lock during loader work or waits; no extra executor or worker.
 * Loaders must not recursively load this same cache. Failures are never cached. */
final class GeoMorphSingleFlight36<V> {
    private final int capacity;
    private final LinkedHashMap<Long,V> completed=new LinkedHashMap<>(16,.75f,true);
    private final HashMap<Long,CompletableFuture<V>> loading=new HashMap<>();
    GeoMorphSingleFlight36(int capacity){if(capacity<=0)throw new IllegalArgumentException();this.capacity=capacity;}
    V get(long key,Supplier<V> loader){
        CompletableFuture<V> future;boolean owner;
        synchronized(this){
            V hit=completed.get(key);if(hit!=null)return hit;
            future=loading.get(key);owner=future==null;
            if(owner){future=new CompletableFuture<>();loading.put(key,future);}
        }
        if(!owner)return future.join();
        try{
            V value=java.util.Objects.requireNonNull(loader.get());
            synchronized(this){
                completed.put(key,value);
                if(completed.size()>capacity)completed.remove(completed.keySet().iterator().next());
                loading.remove(key);
            }
            future.complete(value);return value;
        }catch(RuntimeException|Error e){
            synchronized(this){loading.remove(key);}
            future.completeExceptionally(e);throw e;
        }
    }
    synchronized int size(){return completed.size();}
}
