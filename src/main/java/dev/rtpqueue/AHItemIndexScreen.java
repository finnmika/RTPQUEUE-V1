package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AHItemIndexScreen extends Screen {
    private final Screen parent;
    private final List<Item> all = new ArrayList<>(), visible = new ArrayList<>();
    private TextFieldWidget search;
    private int page;
    public AHItemIndexScreen(Screen parent) {
        super(Text.literal("AH SELL  /  ITEM INDEX"));
        this.parent = parent;
        Registries.ITEM.forEach(all::add);
    }
    @Override protected void init() {
        int c=width/2;
        search=new TextFieldWidget(textRenderer,c-140,42,280,20,Text.literal("Suche"));
        search.setPlaceholder(Text.literal("Itemname oder minecraft:item_id ..."));
        search.setChangedListener(s->{page=0; refresh();});
        addDrawableChild(search);
        addDrawableChild(ButtonWidget.builder(Text.literal("←"),b->page=Math.max(0,page-1)).dimensions(c-100,height-32,30,20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("→"),b->page=Math.min(Math.max(0,(visible.size()-1)/45),page+1)).dimensions(c-64,height-32,30,20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("ÜBERNEHMEN"),b->client.setScreen(parent)).dimensions(c-25,height-32,125,20).build());
        refresh();
    }
    private void refresh(){
        visible.clear(); String q=search==null?"":search.getText().toLowerCase(Locale.ROOT).trim();
        for(Item item:all){Identifier id=Registries.ITEM.getId(item);String n=new ItemStack(item).getName().getString().toLowerCase(Locale.ROOT);
            if(q.isEmpty()||n.contains(q)||id.toString().contains(q))visible.add(item);}
    }
    @Override public void render(DrawContext ctx,int mx,int my,float delta){
        renderBackground(ctx,mx,my,delta); int c=width/2;
        ctx.fill(c-160,12,c+160,height-48,0xE9100B1B);ctx.fill(c-160,12,c+160,15,0xFF9B4DFF);
        ctx.drawCenteredTextWithShadow(textRenderer,title,c,22,0xFFD6B5FF);
        ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("Wähle das Item, das AH Sell überwachen soll"),c,32,0xFFBFA6D8);
        int start=page*45, ox=c-90, oy=78;
        for(int i=0;i<45&&start+i<visible.size();i++){Item item=visible.get(start+i);int x=ox+(i%9)*20,y=oy+(i/9)*20;
            ctx.fill(x,y,x+18,y+18,0xFF30213F);ctx.drawItem(new ItemStack(item),x+1,y+1);
            if(mx>=x&&mx<x+18&&my>=y&&my<y+18)ctx.drawTooltip(textRenderer,Text.literal(new ItemStack(item).getName().getString()+" · "+Registries.ITEM.getId(item)),mx,my);}
        ctx.drawCenteredTextWithShadow(textRenderer,Text.literal("Seite "+(page+1)+"  ·  "+visible.size()+" Items"),c,height-45,0xFFBFA6D8);
        super.render(ctx,mx,my,delta);
    }
    @Override public boolean mouseClicked(Click click,boolean doubled){
        double mx=click.x(),my=click.y();int c=width/2,ox=c-90,oy=78;
        int col=(int)((mx-ox)/20),row=(int)((my-oy)/20);
        if(click.button()==0&&mx>=ox&&my>=oy&&col>=0&&col<9&&row>=0&&row<5){
            int i=page*45+row*9+col;if(i<visible.size()){AHSellModule.setItem(Registries.ITEM.getId(visible.get(i)));return true;}}
        return super.mouseClicked(click,doubled);
    }
}
