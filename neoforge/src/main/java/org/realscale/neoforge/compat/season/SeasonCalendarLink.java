package org.realscale.neoforge.compat.season;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Read-only optional Serene Seasons API adapter. Invoked only on inspector refresh. */
public final class SeasonCalendarLink {
    private static final AtomicBoolean REPORTED = new AtomicBoolean();
    private SeasonCalendarLink() {}
    public record Snapshot(double phase, int day, int yearDays, String localSeason) {}
    public static boolean installed() {
        return ModList.get().isLoaded("sereneseasons");
    }
    public static Optional<Snapshot> read(Level level, BlockPos pos) {
        if (!installed()) return Optional.empty();
        try {
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper");
            Class<?> stateType = Class.forName("sereneseasons.api.season.ISeasonState");
            Object state = helper.getMethod("getSeasonState", Level.class).invoke(null, level);
            if (state == null) return Optional.empty();
            int ticks = (int) stateType.getMethod("getSeasonCycleTicks").invoke(state);
            int total = (int) stateType.getMethod("getCycleDuration").invoke(state);
            int dayDuration = (int) stateType.getMethod("getDayDuration").invoke(state);
            if (total <= 0 || dayDuration <= 0) return Optional.empty();
            boolean tropical = (boolean) helper.getMethod("usesTropicalSeasons", Holder.class)
                .invoke(null, level.getBiome(pos));
            Method season = stateType.getMethod(tropical ? "getTropicalSeason" : "getSubSeason");
            String name = String.valueOf(season.invoke(state));
            int wrapped = Math.floorMod(ticks, total);
            return Optional.of(new Snapshot((double)wrapped / total,
                wrapped / dayDuration, Math.max(1, total / dayDuration), name));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            if (REPORTED.compareAndSet(false, true))
                System.err.println("REALSCALE_SEASON_CALENDAR_UNAVAILABLE: " + e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
