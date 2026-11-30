package org.realscale.neoforge.compat.lostcities.mixin;

import net.minecraft.world.level.WorldGenLevel;
import net.minecraftforge.event.level.LevelEvent;
import org.realscale.neoforge.compat.lostcities.LostCitiesOverworldCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Leaves the RealScale Overworld's spawn selection to Minecraft/RealScale.
 * Lost Cities' profile-based spawn search assumes its own fixed profile datum.
 */
@Pseudo
@Mixin(targets = "mcjty.lostcities.setup.ForgeEventHandlers", remap = false)
public abstract class LostCitiesSpawnPointMixin {
    @Inject(method = "onCreateSpawnPoint", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void realscale$preserveRealScaleSpawn(LevelEvent.CreateSpawnPosition event, CallbackInfo callbackInfo) {
        if (event.getLevel() instanceof WorldGenLevel world
                && LostCitiesOverworldCompat.isRealScaleOverworld(world)) {
            callbackInfo.cancel();
        }
    }
}
