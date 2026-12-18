package org.realscale.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.realscale.neoforge.client.clipmap.GeometryClipmapClient;

/** Unified navigation; no duplicated terrain or clipmap state. */
public final class RealScaleStudioScreen extends Screen {
    private final Screen parent;
    public RealScaleStudioScreen(Screen parent){super(Component.translatable("realscale.settings.title"));this.parent=parent;}
    @Override protected void init(){
        int w=Math.min(244,width-16),x=(width-w)/2;
        int y=Math.max(26,(height-158)/2);
        int step=(height-27-y)/6;step=Math.min(24,Math.max(20,step));
        addRenderableWidget(Button.builder(Component.translatable("realscale.settings.spawn"),
            b->Minecraft.getInstance().setScreen(new RealScaleSpawnScreen(this))).bounds(x,y,w,20).build());
        addRenderableWidget(Button.builder(Component.translatable("realscale.settings.terrain"),
            b->Minecraft.getInstance().setScreen(RealScaleTerrainLabClient.createScreen(this))).bounds(x,y+step,w,20).build());
        addRenderableWidget(Button.builder(Component.translatable("realscale.settings.performance"),
            b->Minecraft.getInstance().setScreen(new RealScalePerformanceStudioScreen(this))).bounds(x,y+2*step,w,20).build());
        Button climate=addRenderableWidget(Button.builder(Component.translatable("realscale.settings.climate"),
            b->Minecraft.getInstance().setScreen(new GeographicClimateInspectorScreen(this))).bounds(x,y+3*step,w,20).build());
        climate.active=Minecraft.getInstance().level!=null;
        addRenderableWidget(Button.builder(toggleLabel(),b->{GeometryClipmapClient.toggleEnabled();b.setMessage(toggleLabel());})
            .bounds(x,y+4*step,w,20).build());
        addRenderableWidget(Button.builder(Component.literal(GeometryClipmapClient.rangeLabel()),b->{
            GeometryClipmapClient.cycleRange();b.setMessage(Component.literal(GeometryClipmapClient.rangeLabel()));
        }).bounds(x,y+5*step,w,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"),b->onClose())
            .bounds(width/2-60,height-23,120,20).build());
    }
    private static Component toggleLabel(){return Component.translatable("realscale.settings.clipmap",
        Component.translatable(GeometryClipmapClient.isEnabled()?"options.on":"options.off"));}
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g,mx,my,dt);super.render(g,mx,my,dt);
        g.drawCenteredString(font,title,width/2,10,0xffffff);
    }
    @Override public void onClose(){Minecraft.getInstance().setScreen(parent);}
}
