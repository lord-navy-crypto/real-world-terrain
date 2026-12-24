package org.realscale.neoforge.mixin;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.realscale.neoforge.RealScaleSpawnAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve verified target when vanilla resolves the shared spawn to a player position.
 * Saved player positions, bed/anchor respawns, foreign worlds and changed /setworldspawn
 * are not redirected. If the selected surface has become unsafe, defer to vanilla. */
@Mixin(ServerPlayer.class)
public abstract class TargetedPlayerSpawnMixin {
    @Inject(method="adjustSpawnLocation",at=@At("HEAD"),cancellable=true)
    private void realscale$selectedSpawn(ServerLevel world,BlockPos proposed,CallbackInfoReturnable<BlockPos> cir){
        var anchor=RealScaleSpawnAnchor.active(world);
        if(anchor!=null&&anchor.pos().equals(proposed)&&RealScaleSpawnAnchor.safe(world,proposed)){
            cir.setReturnValue(proposed);
        }
    }
}
