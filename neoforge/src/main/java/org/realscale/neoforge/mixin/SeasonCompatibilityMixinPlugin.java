package org.realscale.neoforge.mixin;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.realscale.neoforge.compat.season.SeasonBridgePolicy;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select one weather owner before any competing injection can be applied. */
public final class SeasonCompatibilityMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> NATIVE_WEATHER = Set.of(
        "ExtendedServerWeatherMixin", "ExtendedClientWeatherMixin",
        "ExtendedBiomeWeatherMixin", "ExtendedLevelWeatherMixin");
    private static final Set<String> SERENE_BRIDGE = Set.of(
        "SeasonScopedBiomeTemperatureMixin", "SereneSeasonHooksMixin");
    private static final AtomicBoolean REPORTED = new AtomicBoolean();

    @Override public boolean shouldApplyMixin(String target, String mixin) {
        String name = mixin.substring(mixin.lastIndexOf('.') + 1);
        if (!NATIVE_WEATHER.contains(name) && !SERENE_BRIDGE.contains(name)) return true;
        LoadingModList mods = FMLLoader.getLoadingModList();
        if (mods == null) throw new IllegalStateException("RealScale: LoadingModList unavailable during season Mixin selection");
        String version = mods.getMods().stream()
            .filter(m -> "sereneseasons".equals(m.getModId()))
            .map(m -> m.getVersion().toString()).findFirst().orElse(null);
        var mode = SeasonBridgePolicy.select(version);
        if (REPORTED.compareAndSet(false, true)) {
            System.err.println("REALSCALE_SEASON_MODE=" + mode + " sereneseasons=" + version);
            if (mode == SeasonBridgePolicy.Mode.SERENE_UNVERIFIED)
                System.err.println("REALSCALE_SEASON_WARNING: unknown Serene Seasons version; seasonal weather owned by Serene Seasons; Extended weather altitude bridge inactive.");
        }
        return NATIVE_WEATHER.contains(name) ? SeasonBridgePolicy.nativeWeather(mode) : SeasonBridgePolicy.bridge(mode);
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
