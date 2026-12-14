package org.realscale.neoforge.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Keep every new NoiseChunk redirect absent from ordinary installations. */
public final class ExtendedSkyCellMixinPlugin implements IMixinConfigPlugin {
    private static final boolean ENABLED=Boolean.getBoolean("realscale.extended.skyCellFastPath")
            && !Boolean.getBoolean("realscale.extended.referenceNoise");
    @Override public void onLoad(String mixinPackage) {
        System.err.println("REALSCALE_EXTENDED_SKY_CELL_MIXINS enabled="+ENABLED);
    }
    @Override public boolean shouldApplyMixin(String target,String mixin){return ENABLED;}
    @Override public String getRefMapperConfig(){return null;}
    @Override public void acceptTargets(Set<String> mine,Set<String> other){}
    @Override public List<String> getMixins(){return null;}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info){}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info){}
}
