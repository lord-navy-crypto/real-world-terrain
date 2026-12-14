package org.realscale.neoforge.mixin;

import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.world.level.Level;
import org.realscale.neoforge.NativeSectionBufferScope;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ViewArea.class)
abstract class NativeTallViewAreaMixin {
    @Shadow @Final protected Level level;
    @Unique private Boolean realscale$tallWorld;

    // The synthetic outer dispatcher is the first constructor argument.
    // Leave ALL section slots and their native adjacency/order intact.
    @Redirect(method = "createSections", at = @At(value = "NEW",
            target = "(Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;IIII)Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;"))
    private SectionRenderDispatcher.RenderSection realscale$constructNativeSection(
            SectionRenderDispatcher dispatcher, int index, int x, int y, int z) {
        if (realscale$tallWorld == null) {
            String type = level.dimensionTypeRegistration().unwrapKey()
                    .map(key -> key.location().toString()).orElse("");
            realscale$tallWorld = NativeSectionBufferScope.supports(
                    type, level.getMinBuildHeight(), level.getHeight());
        }
        if (!realscale$tallWorld)
            return dispatcher.new RenderSection(index, x, y, z);

        boolean previous = NativeSectionBufferScope.enter();
        try {
            return dispatcher.new RenderSection(index, x, y, z);
        } finally {
            NativeSectionBufferScope.restore(previous);
        }
    }
}
