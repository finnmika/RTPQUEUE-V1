package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class RTPQueueConfigScreen extends Screen {
    public RTPQueueConfigScreen() { super(Text.literal("RTPQueue Einstellungen")); }

    @Override
    protected void init() {
        int center = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Item-Index öffnen"),
                button -> client.setScreen(new ItemIndexScreen(this)))
                .dimensions(center - 100, height / 2 - 12, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Schließen"), button -> close())
                .dimensions(center - 100, height / 2 + 18, 200, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 55, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Ausgewählte Items: " + RTPQueueClient.selectedItems().size()),
                width / 2, height / 2 - 35, 0xAAAAAA);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("R = Start | P = Stop | O = Menü"),
                width / 2, height / 2 + 55, 0xAAAAAA);
    }
}
