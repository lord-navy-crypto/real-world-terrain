package org.realscale.neoforge.mixin;

import java.util.Queue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.realscale.neoforge.ClientChunkUploadBudget;
import org.realscale.neoforge.ClientUploadQueueProbe24;
import org.realscale.neoforge.RealScaleChunkUploadClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Default DISABLED. In the opt-in physical client, timeslice the ORIGINAL
 * pending upload Runnables without changing order, content or chunk radius.
 * Interception falls back to vanilla outside an active gameplay render frame.
 */
@Mixin(value=SectionRenderDispatcher.class,remap=false)
public abstract class VanillaSectionUploadBudgetMixin implements ClientUploadQueueProbe24 {
    @Shadow @Final private Queue<Runnable> toUpload;
    @Unique private boolean realscale$drainSynchronously;
    @Override public int realscale$pendingUpTo(int limit){
        return ClientUploadQueueProbe24.countUpTo(toUpload,limit);
    }

    /**
     * Vanilla may synchronously await queue completion on world reload or
     * renderer teardown. Never defer uploads inside a blocking drain.
     */
    @Inject(method="blockUntilClear",at=@At("HEAD"),remap=false)
    private void realscale$enterBlockingDrain(CallbackInfo callback){
        realscale$drainSynchronously=true;
    }

    @Inject(method="blockUntilClear",at=@At("RETURN"),remap=false)
    private void realscale$exitBlockingDrain(CallbackInfo callback){
        realscale$drainSynchronously=false;
    }

    @Inject(method="uploadAllPendingUploads",at=@At("HEAD"),
            cancellable=true,remap=false)
    private void realscale$limitPendingUploadFrame(CallbackInfo callback) {
        ClientChunkUploadBudget budget=RealScaleChunkUploadClient.BUDGET;
        if(realscale$drainSynchronously || !budget.active())return;
        // Never interfere with initialization, menus or pause transitions.
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.screen!=null)return;
        if(toUpload.isEmpty())return;
        while(budget.canTakeTask()){
            Runnable pending=toUpload.poll();
            if(pending==null)break;
            long begin=System.nanoTime();
            try{
                pending.run(); // Exactly the original vanilla upload Runnable
            }finally{
                budget.completed(System.nanoTime()-begin);
            }
        }
        if(!toUpload.isEmpty())budget.recordDeferred();
        // No Runnable was discarded. The next frame resumes FIFO uploads.
        callback.cancel();
    }
}
