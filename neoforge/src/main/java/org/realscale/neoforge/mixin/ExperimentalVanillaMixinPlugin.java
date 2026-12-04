package org.realscale.neoforge.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Experimental only. Explicitly opt in with -Drealscale.experimental.beardifier.ycull=true. */
public final class ExperimentalVanillaMixinPlugin implements IMixinConfigPlugin {
    private static final String FLAG="realscale.experimental.beardifier.ycull";
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig(){return null;}
    @Override public boolean shouldApplyMixin(String target,String mixin) {
        if(mixin.endsWith(".GeoMorphVerticalFillMixin")||mixin.endsWith(".GeoMorphPreliminarySurfaceMixin")||mixin.endsWith(".GeoMorphNoiseChunkInvoker")){
            boolean enabled=Boolean.getBoolean("realscale.experimental.geomorph.verticalFill");
            System.err.println("REALSCALE_GEOMORPH_MIXIN_DECISION: "+mixin+" enabled="+enabled);
            return enabled;
        }
        boolean enabled=mixin.endsWith(".BeardifierYHeightCullMixin")
                && Boolean.parseBoolean(System.getProperty(FLAG,"false"));
        System.err.println("REALSCALE_EXPERIMENT_BEARDIFIER_MIXIN_DECISION: "+
                mixin+" enabled="+enabled);
        return enabled;
    }
    @Override public void acceptTargets(Set<String> mine,Set<String> other) {}
    @Override public List<String> getMixins(){return null;}
    @Override public void preApply(String target,ClassNode node,String mixin,
            IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String mixin,
            IMixinInfo info) {}
}
