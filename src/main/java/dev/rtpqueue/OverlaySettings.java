package dev.rtpqueue;

import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class OverlaySettings {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("rtpqueue-overlays.properties");
    private static int rtpX=18, rtpY=18, rtpW=210, rtpH=140;
    private static int ahX=18, ahY=170, ahW=230, ahH=76;
    private OverlaySettings() {}
    static void load() {
        if (!Files.exists(FILE)) return;
        try {
            for (String line : Files.readAllLines(FILE)) {
                String[] p=line.split("=",2); if(p.length!=2) continue;
                int v; try { v=Integer.parseInt(p[1].trim()); } catch(Exception e) { continue; }
                switch(p[0]) {
                    case "rtpX" -> rtpX=v; case "rtpY" -> rtpY=v;
                    case "rtpW" -> rtpW=clamp(v,130,600); case "rtpH" -> rtpH=clamp(v,50,500);
                    case "ahX" -> ahX=v; case "ahY" -> ahY=v;
                    case "ahW" -> ahW=clamp(v,150,600); case "ahH" -> ahH=clamp(v,50,300);
                }
            }
        } catch(IOException ignored) {}
    }
    private static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    static void save(){try{Files.createDirectories(FILE.getParent());Files.writeString(FILE,
        "rtpX="+rtpX+"\nrtpY="+rtpY+"\nrtpW="+rtpW+"\nrtpH="+rtpH+"\nahX="+ahX+"\nahY="+ahY+"\nahW="+ahW+"\nahH="+ahH+"\n");}catch(IOException ignored){}}
    static int rtpX(){return rtpX;} static int rtpY(){return rtpY;} static int rtpWidth(){return rtpW;} static int rtpHeight(){return rtpH;}
    static int ahX(){return ahX;} static int ahY(){return ahY;} static int ahWidth(){return ahW;} static int ahHeight(){return ahH;}
    static void setRtpPosition(int x,int y){rtpX=x;rtpY=y;save();}
    static void setAhPosition(int x,int y){ahX=x;ahY=y;save();}
    static void setRtpSize(int w,int h){rtpW=clamp(w,130,600);rtpH=clamp(h,50,500);save();}
    static void setAhSize(int w,int h){ahW=clamp(w,150,600);ahH=clamp(h,50,300);save();}
    static void resetRtp(){rtpX=18;rtpY=18;rtpW=210;rtpH=140;save();}
    static void resetAh(){ahX=18;ahY=170;ahW=230;ahH=76;save();}
}
