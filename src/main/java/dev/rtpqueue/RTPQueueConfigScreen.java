package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.List;

public final class RTPQueueConfigScreen extends Screen {
    private boolean waitingForToggleKey,waitingForMenuKey;
    public RTPQueueConfigScreen(){super(Text.literal("RTPQUEUE  /  CONTROL CENTER"));}
    @Override protected void init(){
        int c=width/2,top=height/2-76;
        addDrawableChild(ButtonWidget.builder(Text.literal(RTPQueueClient.isRunning()?"■  SCAN STOPPEN":"▶  SCAN STARTEN"),b->{if(RTPQueueClient.isRunning())RTPQueueClient.stopFromMenu();else RTPQueueClient.startFromMenu();clearAndInit();}).dimensions(c-140,top,280,23).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("SCAN-TASTE  ·  "+RTPQueueClient.toggleKeyText().getString()),b->{waitingForToggleKey=true;waitingForMenuKey=false;b.setMessage(Text.literal("Taste drücken · ESC zum Abbrechen"));}).dimensions(c-140,top+30,136,21).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("MENÜ-TASTE  ·  "+RTPQueueClient.menuKeyText().getString()),b->{waitingForMenuKey=true;waitingForToggleKey=false;b.setMessage(Text.literal("Taste drücken · ESC zum Abbrechen"));}).dimensions(c+4,top+30,136,21).build());
        addDrawableChild(new SliderWidget(c-140,top+58,280,20,Text.literal("RTPQUEUE DELAY  ·  "+String.format(java.util.Locale.ROOT,"%.1f",RTPQueueClient.queueCommandDelaySeconds())+" s"),RTPQueueClient.queueCommandDelaySeconds()/2.0){
            @Override protected void updateMessage(){setMessage(Text.literal("RTPQUEUE DELAY  ·  "+String.format(java.util.Locale.ROOT,"%.1f",value*2.0)+" s"));}
            @Override protected void applyValue(){RTPQueueClient.setQueueCommandDelay(Math.round(value*20.0)/10.0);}
        });
        addDrawableChild(ButtonWidget.builder(Text.literal("ITEM INDEX  /  FAVORITEN"),b->client.setScreen(new ItemIndexScreen(this))).dimensions(c-140,top+88,280,21).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("SPIELER-BLACKLIST"),b->client.setScreen(new PlayerBlacklistScreen(this))).dimensions(c-140,top+115,280,21).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("OVERLAY ANPASSEN"),b->client.setScreen(new OverlayEditorScreen(this))).dimensions(c-140,top+142,280,21).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("✦  AH SELL  ·  NÄCHSTE SEITE  →"),b->client.setScreen(new AHSellScreen(this))).dimensions(c-140,top+169,280,24).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("SCHLIESSEN"),b->close()).dimensions(c-140,top+199,280,20).build());
    }
    @Override public boolean keyPressed(KeyInput input){
        if(waitingForToggleKey||waitingForMenuKey){if(input.key()==GLFW.GLFW_KEY_ESCAPE){waitingForToggleKey=false;waitingForMenuKey=false;clearAndInit();return true;}InputUtil.Key key=InputUtil.fromKeyCode(input);if(waitingForToggleKey)RTPQueueClient.setToggleKey(key);else RTPQueueClient.setMenuKey(key);waitingForToggleKey=false;waitingForMenuKey=false;clearAndInit();return true;}return super.keyPressed(input);
    }
    @Override public void render(DrawContext ctx,int mx,int my,float delta){
        renderBackground(ctx,mx,my,delta);int c=width/2,top=height/2-112;
        ctx.fill(c-166,top,c+166,top+350,0xE9100B1B);ctx.fill(c-166,top,c+166,top+3,0xFF9B4DFF);
        ctx.fill(c-154,top+12,c+154,top+42,0xFF21162F);
        ctx.drawCenteredTextWithShadow(textRenderer,title,c,top+22,0xFFD6B5FF);
        ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("CONTROL CENTER  ·  FABRIC 1.21.11"),c,top+51,0xFFBFA6D8);
        ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("STATUS  "+(RTPQueueClient.isRunning()?"● SCAN AKTIV":"● INAKTIV")),c,top+68,RTPQueueClient.isRunning()?0xFF65F59A:0xFFB7A8C8);
        ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("AUSGEWÄHLTE ITEMS  ·  "+RTPQueueClient.selectedItems().size()),c,top+95,0xFFE9D9FF);
        ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("Delay: 0–2 Sekunden  ·  Taste "+RTPQueueClient.toggleKeyText().getString()),c,top+152,0xFFBFA6D8);
        List<String> names=RTPQueueClient.scannedNames();ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("GESCANNT  ·  "+names.size()+" SPIELER"),c,top+231,0xFFE9D9FF);
        int shown=Math.min(5,names.size());for(int i=0;i<shown;i++)ctx.drawCenteredTextWithShadow(textRenderer,Text.literal(names.get(i)),c,top+244+i*10,0xFFBFA6D8);
        if(names.size()>shown)ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("… und "+(names.size()-shown)+" weitere"),c,top+244+shown*10,0xFF9B83B6);
        super.render(ctx,mx,my,delta);
    }
}
