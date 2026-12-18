package org.realscale.neoforge;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.realscale.neoforge.compat.season.ScopedClimateContext;
import org.realscale.neoforge.compat.season.SeasonBridgePolicy;
import static org.junit.jupiter.api.Assertions.*;

class SeasonBridgePolicyTest {
    @Test void weatherOwnersAreMutuallyExclusive() {
        var nativeMode = SeasonBridgePolicy.select(null);
        var exact = SeasonBridgePolicy.select("10.1.0.9");
        var future = SeasonBridgePolicy.select("10.1.0.10");
        assertTrue(SeasonBridgePolicy.nativeWeather(nativeMode));
        assertFalse(SeasonBridgePolicy.bridge(nativeMode));
        assertFalse(SeasonBridgePolicy.nativeWeather(exact));
        assertTrue(SeasonBridgePolicy.bridge(exact));
        assertFalse(SeasonBridgePolicy.nativeWeather(future));
        assertFalse(SeasonBridgePolicy.bridge(future));
    }
    @Test void nestedNonExtendedScopeRestoresPreviousAndNeverCrossesThreads() {
        var scope = new ScopedClimateContext<String>();
        assertNull(scope.current());
        var outer = scope.enter("extended");
        try {
            assertEquals("extended", scope.current());
            assertNull(CompletableFuture.supplyAsync(scope::current).join());
            var inner = scope.enter(null);
            try { assertNull(scope.current()); }
            finally { scope.restore(inner); }
            assertEquals("extended", scope.current());
            assertThrows(IllegalStateException.class, () -> {
                var old = scope.enter("nested");
                try { throw new IllegalStateException("simulated failure"); }
                finally { scope.restore(old); }
            });
            assertEquals("extended", scope.current());
        } finally { scope.restore(outer); }
        assertNull(scope.current());
    }
    @Test void physicalElevationIsPreservedAcrossTallWorldTranslation() {
        for (int y : new int[]{-2032,-1905,-1805,-905,0,2031}) {
            assertEquals(y - ExtendedVerticalMath.SEA_LEVEL,
                ExtendedVerticalMath.legacyY(y) - ExtendedVerticalMath.LEGACY_SEA_LEVEL);
        }
        assertEquals(3999, ExtendedVerticalMath.legacyY(2031));
    }
}
