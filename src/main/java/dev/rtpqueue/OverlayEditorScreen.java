package dev.rtpqueue;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class OverlayEditorScreen extends Screen {
    private final Screen parent;
    private boolean dragging;

    public OverlayEditorScreen(Screen parent) {
        super(Text.literal("RTPQueue - Overlay anpassen"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Größe -"), button -> RTPQueueClient.changeOverlayScale(-0.1f))
                .dimensions(center - 104, height - 48, 65, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Größe +"), button -> RTPQueueClient.changeOverlayScale(0.1f))
                .dimensions(center - 34, height - 48, 65, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Zurücksetzen"), button -> {
            RTPQueueClient.setOverlayPosition(14, 12);
            RTPQueueClient.resetOverlayScale();
        }).dimensions(center + 36, height - 48, 85, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), button -> client.setScreen(parent))
                .dimensions(center - 40, height - 22, 80, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 18, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Ziehe die Spielerliste mit gedrückter linker Maustaste an die gewünschte Stelle."),
                width / 2, 34, 0xAAAAAA);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Größe: " + Math.round(RTPQueueClient.overlayScale() * 100) + "%"),
                width / 2, 48, 0xAAAAAA);
        int x = width / 2 + RTPQueueClient.overlayX();
        int y = height / 2 + RTPQueueClient.overlayY();
        context.fill(x - 4, y - 4, x + 110, y + 75, 0x88303030);
        RTPQueueClient.drawPlayerList(context, x, y);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            int x = width / 2 + RTPQueueClient.overlayX();
            int y = height / 2 + RTPQueueClient.overlayY();
            if (click.x() >= x - 5 && click.x() <= x + 120 && click.y() >= y - 5 && click.y() <= y + 90) {
                dragging = true;
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (dragging && click.button() == 0) {
            RTPQueueClient.setOverlayPosition(
                    (int) click.x() - width / 2,
                    (int) click.y() - height / 2);
            return true;
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (click.button() == 0) {
            dragging = false;
            return true;
        }
        return super.mouseReleased(click);
    }
}
