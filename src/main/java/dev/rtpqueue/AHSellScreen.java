package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class AHSellScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget priceField, minimumPriceField;
    private boolean waitingForSellKey;
    public AHSellScreen(Screen parent) { super(Text.literal("AH SELL / AUTO MARKET")); this.parent=parent; }

    @Override protected void init() {
        int c=width/2;
        int panelHeight=Math.min(382,Math.max(330,height-12));
        int top=Math.max(6,(height-panelHeight)/2);
        int left=c-142, w=284;
        int compact=panelHeight<360?1:0;
        int gap=compact==1?22:24;
        int y=top+54;
        priceField=new TextFieldWidget(textRenderer,left+10,y,w-20,20,Text.literal("Verkaufspreis"));
        priceField.setPlaceholder(Text.literal("Manueller Verkaufspreis"));
        priceField.setMaxLength(16); priceField.setText(AHSellModule.price());
        priceField.setChangedListener(AHSellModule::setPrice); addDrawableChild(priceField);
        y+=gap;
        addDrawableChild(ButtonWidget.builder(Text.literal("ITEM · "+AHSellModule.itemName()),b->client.setScreen(new AHItemIndexScreen(this))).dimensions(left+10,y,w-20,20).build());
        y+=gap;
        addDrawableChild(ButtonWidget.builder(Text.literal("PREISMODUS · "+(AHSellModule.auto()?"AUTO":"MANUELL")),b->{AHSellModule.toggleAuto();clearAndInit();}).dimensions(left+10,y,w-20,20).build());
        y+=gap;
        addDrawableChild(ButtonWidget.builder(Text.literal("MENGENREGEL · "+modeName()),b->{AHSellModule.cycleMode();clearAndInit();}).dimensions(left+10,y,w-20,20).build());
        y+=gap;
        addDrawableChild(new SliderWidget(left+10,y,w-20,18,Text.literal("VON · "+AHSellModule.min()),(AHSellModule.min()-1)/63.0){
            @Override protected void updateMessage(){setMessage(Text.literal("VON · "+(1+(int)Math.round(value*63))));}
            @Override protected void applyValue(){AHSellModule.setMin(1+(int)Math.round(value*63));}
        });
        y+=21;
        addDrawableChild(new SliderWidget(left+10,y,w-20,18,Text.literal("BIS · "+AHSellModule.max()),(AHSellModule.max()-1)/63.0){
            @Override protected void updateMessage(){setMessage(Text.literal("BIS · "+(1+(int)Math.round(value*63))));}
            @Override protected void applyValue(){AHSellModule.setMax(1+(int)Math.round(value*63));}
        });
        y+=21;
        addDrawableChild(new SliderWidget(left+10,y,w-20,18,Text.literal("AKTIONSABSTAND · "+String.format(java.util.Locale.ROOT,"%.1f",AHSellModule.sellDelaySeconds())+" s"),(AHSellModule.sellDelaySeconds()-0.1)/4.9){
            @Override protected void updateMessage(){setMessage(Text.literal("AKTIONSABSTAND · "+String.format(java.util.Locale.ROOT,"%.1f",0.1+value*4.9)+" s"));}
            @Override protected void applyValue(){AHSellModule.setSellDelaySeconds(Math.round((0.1+value*4.9)*10.0)/10.0);}
        });
        y+=21;
        addDrawableChild(new SliderWidget(left+10,y,w-20,18,Text.literal("MARKTPRÜFUNG NACH · "+AHSellModule.refreshEverySales()),(AHSellModule.refreshEverySales()-1)/9.0){
            @Override protected void updateMessage(){setMessage(Text.literal("MARKTPRÜFUNG NACH · "+(1+(int)Math.round(value*9))+" VERKÄUFEN"));}
            @Override protected void applyValue(){AHSellModule.setRefreshEverySales(1+(int)Math.round(value*9));}
        });
        y+=gap;
        minimumPriceField=new TextFieldWidget(textRenderer,left+10,y,w-20,20,Text.literal("Mindestpreis"));
        minimumPriceField.setPlaceholder(Text.literal("Mindestpreis in Dollar"));
        minimumPriceField.setMaxLength(16); minimumPriceField.setText(AHSellModule.minimumSellPrice());
        minimumPriceField.setChangedListener(AHSellModule::setMinimumSellPrice); addDrawableChild(minimumPriceField);
        y+=gap;
        addDrawableChild(ButtonWidget.builder(Text.literal("START/STOP-TASTE · "+RTPQueueClient.ahSellKeyText().getString()),b->{waitingForSellKey=true;b.setMessage(Text.literal("Taste drücken · ESC abbrechen"));}).dimensions(left+10,y,w-20,20).build());
        y+=gap;
        addDrawableChild(ButtonWidget.builder(Text.literal(AHSellModule.enabled()?"■ VERKAUF STOPPEN":"▶ VERKAUF STARTEN"),b->{AHSellModule.toggle();clearAndInit();}).dimensions(left+10,y,w-20,22).build());
        y+=gap;
        addDrawableChild(ButtonWidget.builder(Text.literal("← ZURÜCK ZU RTPQUEUE"),b->client.setScreen(parent)).dimensions(left+10,y,w-20,20).build());
    }

    private String modeName(){return switch(AHSellModule.mode()){case 0->"GENAU";case 1->"MINDESTENS";default->"BEREICH";};}

    @Override public boolean keyPressed(KeyInput input) {
        if(waitingForSellKey) {
            if(input.key()==GLFW.GLFW_KEY_ESCAPE){waitingForSellKey=false;clearAndInit();return true;}
            RTPQueueClient.setAHSellKey(InputUtil.fromKeyCode(input));
            waitingForSellKey=false;clearAndInit();return true;
        }
        return super.keyPressed(input);
    }

    @Override public void render(DrawContext context,int mouseX,int mouseY,float delta){
        renderBackground(context,mouseX,mouseY,delta);
        int c=width/2, panelHeight=Math.min(354,Math.max(300,height-12)), top=Math.max(6,(height-panelHeight)/2);
        int left=c-152;
        context.fill(left,top,c+152,top+panelHeight,0xE9100B1B);
        context.fill(left,top,c+152,top+3,0xFF9B4DFF);
        context.fill(left+10,top+9,c+142,top+34,0xFF21162F);
        context.drawCenteredTextWithShadow(textRenderer,Text.literal("✦ AH SELL · AUTO MARKET ✦"),c,top+18,0xFFD6B5FF);
        context.drawCenteredTextWithShadow(textRenderer,Text.literal("Unterbietet um 10 $ · Mindestpreis "+AHSellModule.minimumSellPrice()+" $ · Abstand "+String.format(java.util.Locale.ROOT,"%.1f",AHSellModule.sellDelaySeconds())+" s"),c,top+39,0xFFBFA6D8);
        context.drawCenteredTextWithShadow(textRenderer,Text.literal("Marktprüfung: alle "+AHSellModule.refreshEverySales()+" · noch "+AHSellModule.salesUntilRefresh()"),c,top+panelHeight-17,0xFFFFC56B);
        super.render(context,mouseX,mouseY,delta);
    }
}
