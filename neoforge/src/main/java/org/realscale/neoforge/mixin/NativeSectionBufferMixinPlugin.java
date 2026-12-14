package org.realscale.neoforge.mixin;

import java.util.List;
import java.util.Set;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** No competing renderer hooks; an explicit client-only experiment. */
public final class NativeSectionBufferMixinPlugin implements IMixinConfigPlugin {
    private Boolean enabled;
    @Override public void onLoad(String mixinPackage) {}
    private boolean checkCompatibility() {
        if (!Boolean.getBoolean("realscale.client.native_section_buffers")
                || FMLLoader.getDist() != Dist.CLIENT) return false;
        var mods = FMLLoader.getLoadingModList();
        if (mods == null) return false; // cannot establish compatibility: retain vanilla
        for (String id : List.of("sodium", "embeddium", "rubidium", "iris", "oculus",
                "optifine", "vulkanmod", "canvas", "nvidium", "distanthorizons")) {
            if (mods.getModFileById(id) != null) return false;
        }
        // OptiFine can also be installed as a transformation service.
        if (getClass().getClassLoader().getResource("net/optifine/Config.class") != null
                || getClass().getClassLoader().getResource("optifine/OptiFineTransformationService.class") != null)
            return false;
        return true;
    }
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (enabled == null) {
            enabled = checkCompatibility();
            System.err.println("REALSCALE_NATIVE_SECTION_BUFFERS enabled=" + enabled);
        }
        return enabled;
    }
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
