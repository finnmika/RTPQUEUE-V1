package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public final class AHSellScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget priceField;
    private int minCount = 1, maxCount = 64;
    private int countMode = 0;
    private boolean automaticPrice = false;
    private boolean enabled = false;

    public AHSellScreen(Screen parent) {
        super(Text.literal("AH SELL  /  AUTO MARKET"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int c = width / 2;
        int left = c - 150;
        priceField = new TextFieldWidget(textRenderer, left + 18, 116, 264, 22, Text.literal("Preis"));
        priceField.setPlaceholder(Text.literal("Verkaufspreis eingeben ..."));
        priceField.setMaxLength(16);
        addDrawableChild(priceField);

        addDrawableChild(ButtonWidget.builder(Text.literal("ITEM AUSWÄHLEN"),
                b -> client.setScreen(new AHItemIndexScreen(this)))
                .dimensions(left + 18, 158, 264, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("PREIS: " + (automaticPrice ? "AUTO" : "MANUELL")),
                b -> { automaticPrice = !automaticPrice; clearAndInit(); })
                .dimensions(left + 18, 190, 264, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("MENGE: " + modeName()),
                b -> { countMode = (countMode + 1) % 3; clearAndInit(); })
                .dimensions(left + 18, 222, 264, 22).build());
        addDrawableChild(new SliderWidget(left + 18, 254, 264, 20,
                Text.literal("Von: " + minCount + " Items"), (minCount - 1) / 63.0) {
            @Override protected void updateMessage() {
                minCount = 1 + (int)Math.round(value * 63);
                if (maxCount < minCount) maxCount = minCount;
                setMessage(Text.literal("Von: " + minCount + " Items"));
            }
            @Override protected void applyValue() { }
        });
        addDrawableChild(new SliderWidget(left + 18, 282, 264, 20,
                Text.literal("Bis: " + maxCount + " Items"), (maxCount - 1) / 63.0) {
            @Override protected void updateMessage() {
                maxCount = 1 + (int)Math.round(value * 63);
                if (minCount > maxCount) minCount = maxCount;
                setMessage(Text.literal("Bis: " + maxCount + " Items"));
            }
            @Override protected void applyValue() { }
        });
        addDrawableChild(ButtonWidget.builder(Text.literal(enabled ? "VERKAUF STOPPEN" : "VERKAUF STARTEN"),
                b -> { enabled = !enabled; clearAndInit(); })
                .dimensions(left + 18, 318, 264, 25).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("← ZURÜCK ZU RTPQUEUE"),
                b -> client.setScreen(parent))
                .dimensions(left + 18, 354, 264, 20).build());
    }

    private String modeName() {
        return switch (countMode) {
            case 0 -> "GENAU";
            case 1 -> "MINDESTENS";
            default -> "BEREICH";
        };
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int c = width / 2, left = c - 168, top = 72;
        context.fill(left, top, c + 168, 390, 0xE9100B1B);
        context.fill(left, top, c + 168, top + 3, 0xFF9B4DFF);
        context.fill(left + 12, top + 12, c + 156, top + 42, 0xFF21162F);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("✦  AH SELL  ✦"), c, top + 22, 0xFFD6B5FF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("AUTOMATISCHER AUKTIONS-ASSISTENT"), c, top + 52, 0xFFBFA6D8);
        context.drawTextWithShadow(textRenderer, Text.literal("VERKAUFSPREIS"), left + 18, 101, 0xFFE9D9FF);
        context.drawTextWithShadow(textRenderer, Text.literal("ITEM & MENGENREGEL"), left + 18, 145, 0xFFE9D9FF);
        context.drawTextWithShadow(textRenderer, Text.literal("MENGENBEREICH  ·  1–64"), left + 18, 242, 0xFFE9D9FF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Status: " + (enabled ? "AKTIV" : "BEREIT")),
                c, 375, enabled ? 0xFF65F59A : 0xFFB7A8C8);
        super.render(context, mouseX, mouseY, delta);
    }
}
