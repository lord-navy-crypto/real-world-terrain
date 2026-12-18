package org.realscale.neoforge.compat.season;

import net.minecraft.world.level.LevelReader;
import org.realscale.neoforge.VerticalEcology;

/** Only the exact Extended dimension can activate this weather temperature adapter. */
public final class SeasonTemperatureScope {
    private static final ScopedClimateContext<LevelReader> SCOPE = new ScopedClimateContext<>();
    private SeasonTemperatureScope() {}
    public static LevelReader enter(LevelReader level) {
        return SCOPE.enter(level != null && VerticalEcology.isExtended(level) ? level : null);
    }
    public static void restore(LevelReader previous) { SCOPE.restore(previous); }
    public static LevelReader current() { return SCOPE.current(); }
}
