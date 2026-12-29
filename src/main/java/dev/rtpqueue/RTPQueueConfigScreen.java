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
    private boolean waitingForToggleKey;
    private boolean waitingForMenuKey;

    public RTPQueueConfigScreen() {
        super(Text.literal("RTPQueue"));
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = height / 2 - 60;

        addDrawableChild(ButtonWidget.builder(Text.literal("Scan " + (RTPQueueClient.isRunning() ? "stoppen" : "starten")),
                button -> {
                    if (RTPQueueClient.isRunning()) RTPQueueClient.stopFromMenu();
                    else RTPQueueClient.startFromMenu();
                    clearAndInit();
                }).dimensions(center - 102, top, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Scan-Taste: " + RTPQueueClient.toggleKeyText().getString()),
                button -> {
                    waitingForToggleKey = true;
                    waitingForMenuKey = false;
                    button.setMessage(Text.literal("Drücke eine Taste... (ESC = Abbrechen)"));
                }).dimensions(center - 102, top + 26, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Menü-Taste: " + RTPQueueClient.menuKeyText().getString()),
                button -> {
                    waitingForMenuKey = true;
                    waitingForToggleKey = false;
                    button.setMessage(Text.literal("Drücke eine Taste... (ESC = Abbrechen)"));
                }).dimensions(center - 102, top + 52, 204, 20).build());

        addDrawableChild(new SliderWidget(center - 102, top + 78, 204, 20,
                Text.literal(" /rtpqueue Delay: " + String.format(java.util.Locale.ROOT, "%.1f", RTPQueueClient.queueCommandDelaySeconds()) + " s"),
                RTPQueueClient.queueCommandDelaySeconds() / 2.0) {
            @Override
            protected void updateMessage() {
                setMessage(Text.literal(" /rtpqueue Delay: " + String.format(java.util.Locale.ROOT, "%.1f", value * 2.0) + " s"));
            }

            @Override
            protected void applyValue() {
                RTPQueueClient.setQueueCommandDelay(Math.round(value * 20.0) / 10.0);
            }
        });

        addDrawableChild(ButtonWidget.builder(Text.literal("Item-Index / Suche / Favoriten"),
                button -> client.setScreen(new ItemIndexScreen(this)))
                .dimensions(center - 102, top + 104, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Spieler-Blacklist verwalten"),
                button -> client.setScreen(new PlayerBlacklistScreen(this)))
                .dimensions(center - 102, top + 130, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Spielerliste positionieren / Größe ändern"),
                button -> client.setScreen(new OverlayEditorScreen(this)))
                .dimensions(center - 102, top + 156, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Schließen"), button -> close())
                .dimensions(center - 102, top + 182, 204, 20).build());
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (waitingForToggleKey || waitingForMenuKey) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                waitingForToggleKey = false;
                waitingForMenuKey = false;
                clearAndInit();
                return true;
            }
            InputUtil.Key key = InputUtil.fromKeyCode(input);
            if (waitingForToggleKey) RTPQueueClient.setToggleKey(key);
            else RTPQueueClient.setMenuKey(key);
            waitingForToggleKey = false;
            waitingForMenuKey = false;
            clearAndInit();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);

        int center = width / 2;
        int top = height / 2 - 96;
        context.drawCenteredTextWithShadow(textRenderer, title, center, top, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Status: " + (RTPQueueClient.isRunning() ? "Scan läuft" : "Inaktiv")
                        + " | Taste " + RTPQueueClient.toggleKeyText().getString() + " = An/Aus"),
                center, top + 17, RTPQueueClient.isRunning() ? 0x55FF55 : 0xAAAAAA);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Ausgewählte Items: " + RTPQueueClient.selectedItems().size()),
                center, top + 30, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Delay mit dem Regler einstellen (0–2 Sekunden)"),
                center, top + 86, 0xFFFF55);

        List<String> names = RTPQueueClient.scannedNames();
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Spieler bisher gescannt: " + names.size()),
                center, height / 2 + 104, 0xFFFFFF);
        int shown = Math.min(8, names.size());
        for (int i = 0; i < shown; i++) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal(names.get(i)),
                    center, height / 2 + 116 + i * 10, 0xAAAAAA);
        }
        if (names.size() > shown) {
            context.drawCenteredTextWithShadow(textRenderer,
                    Text.literal("... und " + (names.size() - shown) + " weitere (vollständige Liste im Overlay)"),
                    center, height / 2 + 116 + shown * 10, 0x777777);
        }
    }
}
