package org.realscale.neoforge.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import org.realscale.neoforge.NativeSectionBufferScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native VertexBuffer stays valid for worker tasks; GL allocation happens on bind. */
@Mixin(VertexBuffer.class)
abstract class NativeSectionVertexBufferMixin {
    @Shadow private int vertexBufferId;
    @Shadow private int indexBufferId;
    @Shadow private int arrayObjectId;
    @Unique private boolean realscale$deferred;

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;_glGenBuffers()I"),
            require = 2, allow = 2)
    private int realscale$deferBufferName() {
        if (NativeSectionBufferScope.active()) {
            realscale$deferred = true;
            return 0;
        }
        return GlStateManager._glGenBuffers();
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;_glGenVertexArrays()I"))
    private int realscale$deferArrayName() {
        return realscale$deferred ? 0 : GlStateManager._glGenVertexArrays();
    }

    // Both vanilla mesh and index upload queues bind on the render thread
    // before upload; the original bind and upload execute unchanged.
    @Inject(method = "bind", at = @At("HEAD"))
    private void realscale$allocateOnBind(CallbackInfo ci) {
        if (!realscale$deferred) return;
        RenderSystem.assertOnRenderThread();
        int vertex = 0, index = 0, array = 0;
        try {
            vertex = GlStateManager._glGenBuffers();
            index = GlStateManager._glGenBuffers();
            array = GlStateManager._glGenVertexArrays();
            if (vertex == 0 || index == 0 || array == 0)
                throw new IllegalStateException("Could not allocate native terrain buffer");
        } catch (RuntimeException | Error failure) {
            if (vertex != 0) RenderSystem.glDeleteBuffers(vertex);
            if (index != 0) RenderSystem.glDeleteBuffers(index);
            if (array != 0) RenderSystem.glDeleteVertexArrays(array);
            throw failure;
        }
        vertexBufferId = vertex;
        indexBufferId = index;
        arrayObjectId = array;
        realscale$deferred = false;
    }

    @Inject(method = "close", at = @At("HEAD"), cancellable = true)
    private void realscale$closeUnallocated(CallbackInfo ci) {
        if (!realscale$deferred) return;
        // Preserve vanilla isInvalid() and prevent resurrection after close.
        vertexBufferId = indexBufferId = arrayObjectId = -1;
        realscale$deferred = false;
        ci.cancel();
    }
}
