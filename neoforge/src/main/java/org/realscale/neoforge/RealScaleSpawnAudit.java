package org.realscale.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Server CI executes the actual vanilla player spawn resolver with a mock player.
 * No fake player is registered or connected. Real login coordinates are logged separately. */
@EventBusSubscriber(modid="realscale")
public final class RealScaleSpawnAudit {
    @SubscribeEvent public static void serverStarted(ServerStartedEvent event){
        if(!Boolean.getBoolean("realscale.spawn.audit"))return;
        var world=event.getServer().overworld();
        var anchor=RealScaleSpawnAnchor.active(world);
        if(anchor==null)return;
        var probe=new ServerPlayer(event.getServer(),world,
            new GameProfile(UUID.fromString("4a004e21-dace-4a5f-8f10-c7b31245f6a5"),"RealscaleAudit"),ClientInformation.createDefault());
        var actual=probe.adjustSpawnLocation(world,world.getSharedSpawnPos());
        if(!actual.equals(anchor.pos()))throw new IllegalStateException("Targeted spawn resolver changed verified anchor: "+actual+" != "+anchor.pos());
        System.err.println("REALSCALE_PLAYER_SPAWN_AUDIT x="+actual.getX()+" y="+actual.getY()+" z="+actual.getZ()+" exact=true");
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var world=player.serverLevel();var anchor=RealScaleSpawnAnchor.active(world);
        if(anchor==null)return;
        String key="realscale_target_spawn_reported";
        if(player.getPersistentData().getBoolean(key))return;
        player.getPersistentData().putBoolean(key,true);
        int actual=anchor.pos().getY()-world.getSeaLevel();
        player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("realscale.spawn.result",anchor.requested(),actual,anchor.pos().getY()));
        System.err.println("REALSCALE_PLAYER_LOGIN requested="+anchor.requested()+" anchorY="+anchor.pos().getY()+" actualY="+player.getY()+" x="+player.getX()+" z="+player.getZ());
    }
}
