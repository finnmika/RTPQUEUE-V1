package dev.rtpqueue;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public final class AHSellModule {
    private static final Path FILE=FabricLoader.getInstance().getConfigDir().resolve("ah-sell.properties");
    private static Identifier selectedItem;
    private static String price="1000";
    private static int mode=0,min=1,max=64;
    private static boolean enabled=false,autoPrice=false;
    private static long lastSent=0;
    private static int tick;
    private AHSellModule(){}
    static void load(){if(!Files.exists(FILE))return;try{for(String l:Files.readAllLines(FILE)){
        if(l.startsWith("item="))selectedItem=Identifier.tryParse(l.substring(5));
        else if(l.startsWith("price="))price=l.substring(6);
        else if(l.startsWith("mode="))mode=parse(l.substring(5),0,2,0);
        else if(l.startsWith("min="))min=parse(l.substring(4),1,64,1);
        else if(l.startsWith("max="))max=parse(l.substring(4),1,64,64);
        else if(l.startsWith("auto="))autoPrice=Boolean.parseBoolean(l.substring(5));
    }}catch(IOException ignored){}}
    private static int parse(String s,int lo,int hi,int fallback){try{return Math.max(lo,Math.min(hi,Integer.parseInt(s.trim())));}catch(Exception e){return fallback;}}
    static void save(){try{Files.createDirectories(FILE.getParent());Files.writeString(FILE,"item="+(selectedItem==null?"":selectedItem)+"\nprice="+price+"\nmode="+mode+"\nmin="+min+"\nmax="+max+"\nauto="+autoPrice+"\n");}catch(IOException ignored){}}
    static void tick(MinecraftClient client){
        if(!enabled||client.player==null||client.world==null||++tick%5!=0)return;
        ItemStack stack=client.player.getMainHandStack();
        if(selectedItem==null||stack.isEmpty()||!Registries.ITEM.getId(stack.getItem()).equals(selectedItem))return;
        int n=stack.getCount();boolean valid=mode==0?n==min:mode==1?n>=min:n>=min&&n<=max;
        if(!valid)return;
        long now=System.currentTimeMillis();if(now-lastSent<2500)return;
        if(autoPrice){client.player.sendMessage(Text.literal("AH Sell: Automatischer Preisabruf benötigt noch das genaue /ah-Suchergebnis-Format."),false);enabled=false;save();return;}
        if(price.isBlank()||!price.matches("[0-9]+"))return;
        client.player.networkHandler.sendChatCommand("ah sell "+price);lastSent=now;
    }
    static void setItem(Identifier id){selectedItem=id;save();}
    static String itemName(){return selectedItem==null?"Kein Item gewählt":new ItemStack(Registries.ITEM.get(selectedItem)).getName().getString();}
    static String price(){return price;}
    static void setPrice(String p){price=p;save();}
    static int mode(){return mode;} static void cycleMode(){mode=(mode+1)%3;save();}
    static int min(){return min;} static int max(){return max;}
    static void setMin(int v){min=Math.max(1,Math.min(64,v));if(max<min)max=min;save();}
    static void setMax(int v){max=Math.max(1,Math.min(64,v));if(min>max)min=max;save();}
    static boolean enabled(){return enabled;} static void toggle(){enabled=!enabled;save();}
    static boolean auto(){return autoPrice;} static void toggleAuto(){autoPrice=!autoPrice;save();}
}
