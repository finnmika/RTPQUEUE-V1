package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.List;

public final class RTPQueueConfigScreen extends Screen {
    public RTPQueueConfigScreen() {
        super(Text.literal("RTPQueue"));
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = height / 2 - 48;

        addDrawableChild(ButtonWidget.builder(Text.literal("Scan starten"), button -> {
            RTPQueueClient.startFromMenu();
        }).dimensions(center - 102, top, 100, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Scan stoppen"), button -> {
            RTPQueueClient.stopFromMenu();
        }).dimensions(center + 2, top, 100, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Item-Index / Suche auswählen"),
                button -> client.setScreen(new ItemIndexScreen(this)))
                .dimensions(center - 102, top + 28, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Spielerliste positionieren / Größe ändern"),
                button -> client.setScreen(new OverlayEditorScreen(this)))
                .dimensions(center - 102, top + 56, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Schließen"), button -> close())
                .dimensions(center - 102, top + 84, 204, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);

        int center = width / 2;
        int top = height / 2 - 82;

        context.drawCenteredTextWithShadow(textRenderer, title, center, top, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Status: " + (RTPQueueClient.isRunning() ? "Scan läuft" : "Inaktiv")),
                center, top + 18, RTPQueueClient.isRunning() ? 0x55FF55 : 0xAAAAAA);

        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Ausgewählte Items: " + RTPQueueClient.selectedItems().size()),
                center, top + 32, 0xFFFFFF);

        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Tasten: Start " + RTPQueueClient.startKeyText().getString()
                        + "  |  Stop " + RTPQueueClient.stopKeyText().getString()
                        + "  |  Menü " + RTPQueueClient.menuKeyText().getString()),
                center, top + 47, 0xAAAAAA);

        List<String> names = RTPQueueClient.scannedNames();
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Spieler in diesem Durchlauf: " + names.size()),
                center, height / 2 + 88, 0xFFFFFF);

        int shown = Math.min(5, names.size());
        for (int i = 0; i < shown; i++) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal(names.get(i)),
                    center, height / 2 + 101 + i * 11, 0xAAAAAA);
        }
        if (names.size() > shown) {
            context.drawCenteredTextWithShadow(textRenderer,
                    Text.literal("... und " + (names.size() - shown) + " weitere"),
                    center, height / 2 + 101 + shown * 11, 0x777777);
        }
    }
}
