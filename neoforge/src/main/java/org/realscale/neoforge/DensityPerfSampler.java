package org.realscale.neoforge;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

/**
 * Optional, bounded sampling of actual terrain density and biome-source costs.
 *
 * Disabled by default. Set -Drealscale.density.profile=true on the Minecraft
 * JVM to sample 1/1024 invocations per worker and stage (not every voxel).
 * Exact cache counts are separate: -Drealscale.density.cache_counters=true,
 * or Studio worldgen diagnostics (which retains exact counters by default).
 * Complements WorldgenProfiler, which measures placed Feature.place() calls.
 *
 * The stage profiles are per-call samples, NOT per-chunk completion latency.
 * No worldgen code is changed when measuring and no per-coordinate state is
 * retained. A graceful shutdown reports samples even on short play sessions.
 */
final class DensityPerfSampler {
    static final boolean ENABLED=RealScalePerformanceProfile.worldgenDiagnosticsEnabled()
            || Boolean.getBoolean("realscale.density.profile");
    static final boolean CACHE_COUNTERS=DensityProfilePolicy28.cacheCounters(ENABLED,
            RealScalePerformanceProfile.worldgenDiagnosticsEnabled(),
            System.getProperty("realscale.density.cache_counters"));
    static final int STRIDE=1024;
    enum Stage { OVERWORLD_CAVE, NETHER_CAVE, ECOTONE_BIOME, SKY_BIOME,
        MOUNTAIN_RELIEF, TERRAIN_ARCHETYPE, NATURAL_AUTOMATE_BLEND,
        REAL_DEM_LEGACY, REAL_DEM_SEAMLESS, GEOMORPH_METRIC, EXTENDED_CAVE }
    private static final ThreadLocal<int[]> CALLS=ThreadLocal.withInitial(
            ()->new int[Stage.values().length]);
    // Keep metric-array cardinality coupled to Stage so adding a new
    // sampler cannot accidentally create an out-of-bounds profile access.
    private static final Measurement[] METRICS=
            java.util.Arrays.stream(Stage.values()).map(x->new Measurement())
                    .toArray(Measurement[]::new);

    // Distinguish cheap memo hits from the costly bottom-level climate calls.
    // Counters are opt-in only; production chunk generation pays NO atomics.
    private static final LongAdder ECOTONE_RESULT_HITS=new LongAdder();
    private static final LongAdder ECOTONE_RESULT_MISSES=new LongAdder();
    private static final LongAdder ECOTONE_BASE_HITS=new LongAdder();
    private static final LongAdder ECOTONE_BASE_MISSES=new LongAdder();
    private static final LongAdder HORIZONTAL_MEMO_HITS=new LongAdder();
    private static final LongAdder HORIZONTAL_MEMO_MISSES=new LongAdder();
    private static final LongAdder CAVE_V2_COLUMN_HITS=new LongAdder();
    private static final LongAdder CAVE_V2_COLUMN_MISSES=new LongAdder();
    private static final LongAdder CAVE_V2_FEATURE_EVALUATIONS=new LongAdder();
    private static final LongAdder GEOMORPH_ANCHOR_HITS=new LongAdder();
    private static final LongAdder GEOMORPH_ANCHOR_MISSES=new LongAdder();
    private static final LongAdder GEOMORPH_TRIANGLE_HITS=new LongAdder();
    private static final LongAdder GEOMORPH_TRIANGLE_MISSES=new LongAdder();
    private static final LongAdder GEOMORPH_CELLULAR_SITE_HITS=new LongAdder();
    private static final LongAdder GEOMORPH_CELLULAR_SITE_MISSES=new LongAdder();

    static void caveV2ColumnCacheProbe(boolean hit) {
        if(!CACHE_COUNTERS)return;
        (hit?CAVE_V2_COLUMN_HITS:CAVE_V2_COLUMN_MISSES).increment();
    }

    static void caveV2FeatureEvaluations(int count) {
        if(CACHE_COUNTERS && count>0)CAVE_V2_FEATURE_EVALUATIONS.add(count);
    }

    static String caveV2CacheSnapshot() {
        long hits=CAVE_V2_COLUMN_HITS.sum(),misses=CAVE_V2_COLUMN_MISSES.sum();
        long total=hits+misses;
        double rate=total==0?0.0:hits*100.0/total;
        return "column_hits="+hits+" column_misses="+misses
                +" column_hit_rate_percent="+String.format(java.util.Locale.ROOT,"%.2f",rate)
                +" exact_feature_evaluations="+CAVE_V2_FEATURE_EVALUATIONS.sum();
    }

    static void geomorphAnchorCacheProbe(boolean hit) {
        if(!CACHE_COUNTERS)return;
        (hit?GEOMORPH_ANCHOR_HITS:GEOMORPH_ANCHOR_MISSES).increment();
    }

    static void geomorphCellularSiteProbe(boolean hit) {
        if(!CACHE_COUNTERS)return;
        (hit?GEOMORPH_CELLULAR_SITE_HITS:GEOMORPH_CELLULAR_SITE_MISSES).increment();
    }

    static String geomorphCellularSiteSnapshot() {
        long hits=GEOMORPH_CELLULAR_SITE_HITS.sum(),misses=GEOMORPH_CELLULAR_SITE_MISSES.sum();
        long total=hits+misses;
        double rate=total==0?0.0:hits*100.0/total;
        return "hits="+hits+" misses="+misses
                +" hit_rate_percent="+String.format(java.util.Locale.ROOT,"%.2f",rate);
    }

    static void geomorphTrianglePlanProbe(boolean hit) {
        if(!CACHE_COUNTERS)return;
        (hit?GEOMORPH_TRIANGLE_HITS:GEOMORPH_TRIANGLE_MISSES).increment();
    }

    static String geomorphTrianglePlanSnapshot() {
        long hits=GEOMORPH_TRIANGLE_HITS.sum(),misses=GEOMORPH_TRIANGLE_MISSES.sum();
        long total=hits+misses;
        double rate=total==0?0.0:hits*100.0/total;
        return "hits="+hits+" misses="+misses
                +" hit_rate_percent="+String.format(java.util.Locale.ROOT,"%.2f",rate);
    }

    static String geomorphAnchorCacheSnapshot() {
        long hits=GEOMORPH_ANCHOR_HITS.sum(),misses=GEOMORPH_ANCHOR_MISSES.sum();
        long total=hits+misses;
        double rate=total==0?0.0:hits*100.0/total;
        return "hits="+hits+" misses="+misses
                +" hit_rate_percent="+String.format(java.util.Locale.ROOT,"%.2f",rate);
    }

    static void horizontalMemoProbe(boolean hit) {
        if(!CACHE_COUNTERS)return;
        (hit?HORIZONTAL_MEMO_HITS:HORIZONTAL_MEMO_MISSES).increment();
    }

    static String horizontalMemoSnapshot() {
        long hits=HORIZONTAL_MEMO_HITS.sum();
        long misses=HORIZONTAL_MEMO_MISSES.sum();
        long total=hits+misses;
        double rate=total==0?0.0:hits*100.0/total;
        return "hits="+hits+" misses="+misses
                +" hit_rate_percent="+String.format(java.util.Locale.ROOT,"%.2f",rate);
    }

    static void ecotoneCacheProbe(boolean resolved,boolean hit) {
        if(!CACHE_COUNTERS)return;
        LongAdder counter=resolved
                ? (hit?ECOTONE_RESULT_HITS:ECOTONE_RESULT_MISSES)
                : (hit?ECOTONE_BASE_HITS:ECOTONE_BASE_MISSES);
        counter.increment();
    }

    static String ecotoneCacheSnapshot() {
        return "resolved_hits="+ECOTONE_RESULT_HITS.sum()
                +" resolved_misses="+ECOTONE_RESULT_MISSES.sum()
                +" base_hits="+ECOTONE_BASE_HITS.sum()
                +" base_misses="+ECOTONE_BASE_MISSES.sum();
    }

    static {
        if(ENABLED)Runtime.getRuntime().addShutdownHook(new Thread(()->{
            for(Stage stage:Stage.values())
                if(METRICS[stage.ordinal()].samples.get()>0)
                    System.err.println("[RealScale density profile] "+snapshot(stage));
            if(ECOTONE_RESULT_HITS.sum()+ECOTONE_RESULT_MISSES.sum()>0)
                System.err.println("[RealScale ecotone cache profile] "
                        +ecotoneCacheSnapshot());
            if(HORIZONTAL_MEMO_HITS.sum()+HORIZONTAL_MEMO_MISSES.sum()>0)
                System.err.println("[RealScale horizontal memo profile] "
                        +horizontalMemoSnapshot());
            if(CAVE_V2_COLUMN_HITS.sum()+CAVE_V2_COLUMN_MISSES.sum()>0)
                System.err.println("[RealScale cave V2 memo profile] "
                        +caveV2CacheSnapshot());
            if(GEOMORPH_CELLULAR_SITE_HITS.sum()+GEOMORPH_CELLULAR_SITE_MISSES.sum()>0)
                System.err.println("[RealScale GeoMorph cellular-site cache] "
                        +geomorphCellularSiteSnapshot());
            if(GEOMORPH_TRIANGLE_HITS.sum()+GEOMORPH_TRIANGLE_MISSES.sum()>0)
                System.err.println("[RealScale GeoMorph triangle-plan cache] "
                        +geomorphTrianglePlanSnapshot());
            if(GEOMORPH_ANCHOR_HITS.sum()+GEOMORPH_ANCHOR_MISSES.sum()>0)
                System.err.println("[RealScale GeoMorph anchor cache] "
                        +geomorphAnchorCacheSnapshot());
        },"realscale-density-profile-summary"));
    }

    static long begin(Stage stage) {
        if(!ENABLED)return 0;
        int[] calls=CALLS.get();
        int index=stage.ordinal();
        if((++calls[index] & (STRIDE-1)) != 0) return 0;
        return System.nanoTime();
    }

    static void finish(Stage stage,long started) {
        if(!ENABLED||started==0)return;
        long nanos=Math.max(0,System.nanoTime()-started);
        Measurement m=METRICS[stage.ordinal()];
        m.nanos.add(nanos);
        if(nanos>m.max.get())m.max.accumulateAndGet(nanos,Math::max);
        int bucket=bucket(nanos);
        m.histogram.incrementAndGet(bucket);
        long n=m.samples.incrementAndGet();
        // Exact counters still receive every sampled observation. Limit only
        // synchronous console formatting/IO, not the measured sample stream.
        if((n&4095)==0 && m.reportGate.tryAcquire(System.nanoTime()))
            System.err.println("[RealScale density profile] "+snapshot(stage));
    }

    static String snapshot(Stage stage) {
        Measurement m=METRICS[stage.ordinal()];
        long n=m.samples.get();
        long observedNanos=m.nanos.sum();
        long meanNanos=n==0?0:Math.round(observedNanos/(double)n);
        long meanMicros=n==0?0:Math.round(observedNanos/(double)n/1000.0);
        long target=(long)Math.ceil(n*.95),observed=0,upper=0;
        for(int i=0;i<m.histogram.length();i++) {
            observed+=m.histogram.get(i);
            if(observed>=target&&n>0) {
                upper=i==0?0:(1L<<i)-1;
                break;
            }
        }
        return stage.name()+" samples="+n+" stride="+STRIDE+
                " mean_ns="+meanNanos+" mean_us="+meanMicros+
                " p95_bucket_upper_us="+upper+
                " max_us="+(m.max.get()/1000);
    }

    private static int bucket(long nanos) {
        long micros=nanos/1000;
        if(micros<=0)return 0;
        return Math.min(30,64-Long.numberOfLeadingZeros(micros));
    }

    private static final class Measurement {
        final LongAdder nanos=new LongAdder();
        final AtomicLong samples=new AtomicLong();
        final AtomicLong max=new AtomicLong();
        final AtomicLongArray histogram=new AtomicLongArray(31);
        final DensityReportGate27 reportGate=new DensityReportGate27();
    }
    private DensityPerfSampler(){}
}
