package org.realscale.neoforge;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

final class GeoMorphSpawn39Test {
    @Test void exactWinnerAndEarlyExitBothPresets(){
        for(int sea:new int[]{63,-1905}){
            int target=300;
            var ranked=RealScaleSpawnSearch.rankWide(-112,96,sea,target,(x,z)->sea+target);
            assertEquals(24,ranked.size());
            var calls=new AtomicInteger();
            var probe=RealScaleSpawnSearch.memoize((x,z)->{calls.incrementAndGet();return sea+target;});
            var first=RealScaleSpawnSearch.firstExactWide(ranked,sea,target,probe);
            assertEquals(1,calls.get());
            var full=RealScaleSpawnSearch.verifyWide(ranked,-112,96,sea,target,probe);
            assertEquals(full.getFirst(),first);
            assertEquals(24,calls.get());
        }
    }
    @Test void missedExactReusesAllProbesAndKeepsFallback(){
        int sea=-1905,target=2000;
        var ranked=RealScaleSpawnSearch.rankWide(0,0,sea,target,(x,z)->sea+target);
        var calls=new AtomicInteger();
        var probe=RealScaleSpawnSearch.memoize((x,z)->{calls.incrementAndGet();return x==8?null:sea+target-2;});
        assertNull(RealScaleSpawnSearch.firstExactWide(ranked,sea,target,probe));
        assertEquals(24,calls.get());
        var full=RealScaleSpawnSearch.verifyWide(ranked,0,0,sea,target,probe);
        assertEquals(24,calls.get());
        assertFalse(full.isEmpty());
        assertEquals(1998,full.getFirst().altitude());
    }
    @Test void rankedPredictionIsNotAnExactTieBreaker(){
        int sea=63,target=300;
        var ranked=RealScaleSpawnSearch.rankWide(0,0,sea,target,(x,z)->sea+target+(x==8&&z==8?1:0));
        var exact=RealScaleSpawnSearch.memoize((x,z)->sea+target);
        var first=RealScaleSpawnSearch.firstExactWide(ranked,sea,target,exact);
        assertEquals(RealScaleSpawnSearch.verifyWide(ranked,0,0,sea,target,exact).getFirst(),first);
    }
}
