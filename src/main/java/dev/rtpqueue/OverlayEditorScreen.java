package dev.rtpqueue;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class OverlayEditorScreen extends Screen {
    private final Screen parent;
    private boolean moveRtp, resizeRtp, moveAh, resizeAh;
    private int grabX, grabY;

    public OverlayEditorScreen(Screen parent) {
        super(Text.literal("RTPQueue · Overlay anpassen"));
        this.parent = parent;
    }

    @Override protected void init() {
        int center = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Position & Größe zurücksetzen"), b -> {
            RTPQueueClient.resetOverlay();
            OverlaySettings.resetAh();
        }).dimensions(center - 112, height - 48, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), b -> client.setScreen(parent))
                .dimensions(center + 44, height - 48, 68, 20).build());
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Kopfzeile ziehen = verschieben · rechte untere Ecke ziehen = Größe ändern"),
                width / 2, 29, 0xFFBFA6D8);
        RTPQueueClient.drawPlayerList(context, OverlaySettings.rtpX(), OverlaySettings.rtpY(),
                OverlaySettings.rtpWidth(), OverlaySettings.rtpHeight());
        AHSellModule.renderOverlay(context, true);
        drawResizeGrip(context, OverlaySettings.rtpX(), OverlaySettings.rtpY(),
                OverlaySettings.rtpWidth(), OverlaySettings.rtpHeight());
        drawResizeGrip(context, OverlaySettings.ahX(), OverlaySettings.ahY(),
                OverlaySettings.ahWidth(), OverlaySettings.ahHeight());
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("AH Sell Vorschau wird im Spiel nur angezeigt, wenn der Bot aktiv ist."),
                width / 2, height - 62, 0xFFBFA6D8);
    }

    private void drawResizeGrip(DrawContext c, int x, int y, int w, int h) {
        c.fill(x + w - 10, y + h - 10, x + w, y + h, 0xFF9B4DFF);
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            int x = OverlaySettings.rtpX(), y = OverlaySettings.rtpY();
            int w = OverlaySettings.rtpWidth(), h = OverlaySettings.rtpHeight();
            if (inside(click, x+w-12, y+h-12, 12, 12)) { resizeRtp=true; grabX=(int)click.x(); grabY=(int)click.y(); return true; }
            if (inside(click, x, y, w, 24)) { moveRtp=true; grabX=(int)click.x()-x; grabY=(int)click.y()-y; return true; }
            x=OverlaySettings.ahX(); y=OverlaySettings.ahY(); w=OverlaySettings.ahWidth(); h=OverlaySettings.ahHeight();
            if (inside(click, x+w-12, y+h-12, 12, 12)) { resizeAh=true; grabX=(int)click.x(); grabY=(int)click.y(); return true; }
            if (inside(click, x, y, w, 24)) { moveAh=true; grabX=(int)click.x()-x; grabY=(int)click.y()-y; return true; }
        }
        return super.mouseClicked(click, doubled);
    }

    private boolean inside(Click c, int x, int y, int w, int h) {
        return c.x() >= x && c.x() <= x+w && c.y() >= y && c.y() <= y+h;
    }

    @Override public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (moveRtp) { OverlaySettings.setRtpPosition((int)click.x()-grabX, (int)click.y()-grabY); return true; }
        if (resizeRtp) {
            int w=OverlaySettings.rtpWidth()+(int)click.x()-grabX, h=OverlaySettings.rtpHeight()+(int)click.y()-grabY;
            OverlaySettings.setRtpSize(w,h); grabX=(int)click.x(); grabY=(int)click.y(); return true;
        }
        if (moveAh) { OverlaySettings.setAhPosition((int)click.x()-grabX, (int)click.y()-grabY); return true; }
        if (resizeAh) {
            int w=OverlaySettings.ahWidth()+(int)click.x()-grabX, h=OverlaySettings.ahHeight()+(int)click.y()-grabY;
            OverlaySettings.setAhSize(w,h); grabX=(int)click.x(); grabY=(int)click.y(); return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override public boolean mouseReleased(Click click) {
        if (click.button()==0) { moveRtp=false; resizeRtp=false; moveAh=false; resizeAh=false; return true; }
        return super.mouseReleased(click);
    }
}
