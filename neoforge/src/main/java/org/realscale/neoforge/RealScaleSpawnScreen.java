package org.realscale.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.io.IOException;

/** New-world preference editor. Does not change existing spawn points. */
public final class RealScaleSpawnScreen extends Screen {
    private final Screen parent;
    private boolean targeted;
    private String draft;
    private EditBox input;
    private Button mode,save;
    private Component error=Component.empty();
    public RealScaleSpawnScreen(Screen parent){
        super(Component.translatable("realscale.settings.spawn"));
        this.parent=parent;
        var config=RealScaleSpawnConfig.read();
        targeted=config.targeted();draft=Integer.toString(config.altitude());
    }
    @Override protected void init(){
        int w=Math.min(244,width-16),x=(width-w)/2,y=Math.max(28,height/2-76);
        mode=addRenderableWidget(Button.builder(modeLabel(),b->{
            targeted=!targeted;b.setMessage(modeLabel());refresh();
        }).bounds(x,y,w,20).build());
        input=new EditBox(font,x,y+35,w,20,Component.translatable("realscale.spawn.altitude"));
        input.setMaxLength(4);input.setFilter(s->s.matches("[0-9]{0,4}"));input.setValue(draft);
        input.setResponder(s->{draft=s;error=Component.empty();refresh();});addRenderableWidget(input);
        save=addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->save())
                .bounds(x,height-27,(w-4)/2,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"),b->onClose())
                .bounds(x+(w+4)/2,height-27,(w-4)/2,20).build());
        refresh();
    }
    private Component modeLabel(){return Component.translatable(targeted?"realscale.spawn.targeted":"realscale.spawn.random");}
    private int value(){try{return Integer.parseInt(draft);}catch(NumberFormatException e){return -1;}}
    private void refresh(){
        if(input==null||save==null)return;
        input.setEditable(targeted);save.active=!targeted||(value()>=0&&value()<=RealScaleSpawnConfig.MAX_ALTITUDE);
    }
    private void save(){
        int v=value();if(!targeted&&(v<0||v>RealScaleSpawnConfig.MAX_ALTITUDE))v=RealScaleSpawnConfig.DEFAULT.altitude();
        try{new RealScaleSpawnConfig(targeted,v).save();onClose();}
        catch(IOException|IllegalArgumentException e){error=Component.translatable("realscale.spawn.save_error");}
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g,mx,my,dt);super.render(g,mx,my,dt);
        g.drawCenteredString(font,title,width/2,9,0xffffff);
        int y=Math.max(28,height/2-76);
        g.drawCenteredString(font,Component.translatable("realscale.spawn.altitude"),width/2,y+24,0xb9c8d4);
        g.drawCenteredString(font,Component.translatable("realscale.spawn.range"),width/2,y+59,0xb9c8d4);
        g.drawCenteredString(font,Component.translatable("realscale.spawn.new_world"),width/2,y+71,0xb9c8d4);
        g.drawCenteredString(font,Component.translatable("realscale.spawn.nearest"),width/2,y+83,0xb9c8d4);
        int v=value();
        if(targeted&&v>=0&&v<=RealScaleSpawnConfig.MAX_ALTITUDE){
            int normal=RealScaleSpawnSearch.physicalY(RealScaleSpawnSearch.presetTarget(v,63,2032),63);
            int extended=RealScaleSpawnSearch.physicalY(RealScaleSpawnSearch.presetTarget(v,ExtendedVerticalMath.SEA_LEVEL,2032),ExtendedVerticalMath.SEA_LEVEL);
            g.drawCenteredString(font,Component.translatable("realscale.spawn.coordinates",normal,extended),width/2,y+95,0x96d7ff);
        }
        if(!error.getString().isEmpty())g.drawCenteredString(font,error,width/2,height-39,0xff6666);
    }
    @Override public void onClose(){Minecraft.getInstance().setScreen(parent);}
}
