package org.realscale.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** One settings entry on both the title and genuine pause menu. */
@EventBusSubscriber(modid="realscale",value=Dist.CLIENT)
public final class RealScaleStudioClient {
    private RealScaleStudioClient(){}
    @SubscribeEvent public static void onPauseMenuInit(ScreenEvent.Init.Post event){
        var screen=event.getScreen();
        if(!(screen instanceof TitleScreen)&&!(screen instanceof PauseScreen))return;
        // PauseScreen may be the invisible non-menu overlay during focus loss.
        if(screen instanceof PauseScreen&&Minecraft.getInstance().level==null)return;
        int w=Math.min(148,screen.width-12);
        int x=screen instanceof TitleScreen?6:(screen.width-w)/2;
        int y=screen instanceof TitleScreen?6:Math.max(4,screen.height-26);
        event.addListener(Button.builder(Component.translatable("realscale.settings.title"),
            b->Minecraft.getInstance().setScreen(new RealScaleStudioScreen(screen)))
            .bounds(x,y,w,20).build());
        System.out.println("[RealScale] SETTINGS_ENTRY_INITIALIZED "+screen.getClass().getSimpleName());
    }
}
