package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public final class PlayerBlacklistScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget nameField;
    private String status = "";

    public PlayerBlacklistScreen(Screen parent) {
        super(Text.literal("RTPQueue - Spieler-Blacklist"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        nameField = new TextFieldWidget(textRenderer, center - 100, 42, 145, 20, Text.literal("Spielername"));
        nameField.setMaxLength(17);
        nameField.setPlaceholder(Text.literal("Spielername"));
        addDrawableChild(nameField);
        addDrawableChild(ButtonWidget.builder(Text.literal("Hinzufügen"), button -> {
            String name = nameField.getText().trim();
            if (RTPQueueClient.addBlacklistedName(name)) {
                status = name + " hinzugefügt.";
                nameField.setText("");
                clearAndInit();
            } else {
                status = "Ungültiger Name oder bereits vorhanden.";
            }
        }).dimensions(center + 50, 42, 75, 20).build());

        List<String> names = new ArrayList<>(RTPQueueClient.blacklistedNames());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        int shown = Math.min(10, names.size());
        for (int i = 0; i < shown; i++) {
            String name = names.get(i);
            int y = 76 + i * 22;
            addDrawableChild(ButtonWidget.builder(Text.literal("Entfernen"), button -> {
                RTPQueueClient.removeBlacklistedName(name);
                status = name + " entfernt.";
                clearAndInit();
            }).dimensions(center + 45, y, 80, 20).build());
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Zurück"), button -> client.setScreen(parent))
                .dimensions(center - 45, height - 30, 90, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Spieler auf der Liste werden beim Scannen automatisch übersprungen."),
                width / 2, 29, 0xAAAAAA);

        List<String> names = new ArrayList<>(RTPQueueClient.blacklistedNames());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        int shown = Math.min(10, names.size());
        if (names.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("Noch keine Spieler auf der Blacklist."),
                    width / 2, 86, 0xAAAAAA);
        }
        for (int i = 0; i < shown; i++) {
            context.drawText(textRenderer, Text.literal(names.get(i)), width / 2 - 100, 82 + i * 22, 0xFFFFFF, true);
        }
        if (names.size() > shown) {
            context.drawCenteredTextWithShadow(textRenderer,
                    Text.literal("... und " + (names.size() - shown) + " weitere"),
                    width / 2, 82 + shown * 22, 0xAAAAAA);
        }
        if (!status.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal(status), width / 2, height - 45, 0xFFFF55);
        }
        super.render(context, mouseX, mouseY, delta);
    }
}
