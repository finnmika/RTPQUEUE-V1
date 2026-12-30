package dev.rtpqueue;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.Consumer;
import java.util.function.DoubleFunction;

/** Gemeinsames violettes Design. */
final class Ui {
    static final int BG = 0xF20D0B14, CARD = 0xFF15121F, PANEL = 0xFF21162F, VIOLET = 0xFF7B2CFF,
            LIGHT = 0xFF9B4DFF, TEXT = 0xFFE9D9FF, MUTED = 0xFFBFA6D8,
            GREEN = 0xFF55FF88, RED = 0xFFFF5566, YELLOW = 0xFFFFD855;

    private Ui() {}

    static void frame(DrawContext c, int x, int y, int w, int h, String title) {
        c.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0x337B2CFF);
        c.fill(x, y, x + w, y + h, BG);
        c.fill(x, y, x + w, y + 2, LIGHT);
        c.fill(x + 6, y + 6, x + w - 6, y + 22, PANEL);
        c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, Text.literal(title), x + w / 2, y + 10, TEXT);
    }

    static void card(DrawContext c, int x, int y, int w, int h) {
        c.fill(x, y, x + w, y + h, CARD);
        c.fill(x, y, x + 2, y + h, VIOLET);
    }

    static Button button(int x, int y, int w, int h, String label, Consumer<Button> action) {
        return new Button(x, y, w, h, Text.literal(label), action);
    }

    static final class Button extends ClickableWidget {
        private final Consumer<Button> action;

        private Button(int x, int y, int w, int h, Text label, Consumer<Button> action) {
            super(x, y, w, h, label);
            this.action = action;
        }

        @Override protected void renderWidget(DrawContext c, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            if (isHovered()) c.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0x669B4DFF);
            c.fill(x, y, x + w, y + h, isHovered() ? VIOLET : PANEL);
            c.fill(x, y + h - 1, x + w, y + h, LIGHT);
            var font = MinecraftClient.getInstance().textRenderer;
            String label = getMessage().getString();
            if (font.getWidth(label) > w - 6) label = font.trimToWidth(label, w - 12) + "…";
            c.drawCenteredTextWithShadow(font, Text.literal(label), x + w / 2, y + (h - 8) / 2, TEXT);
        }

        @Override public void onClick(Click click, boolean doubled) { action.accept(this); }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }

    static SliderWidget slider(int x, int y, int w, double start, DoubleFunction<String> label, Consumer<Double> apply) {
        return new SliderWidget(x, y, w, 18, Text.literal(label.apply(start)), start) {
            @Override protected void updateMessage() { setMessage(Text.literal(label.apply(value))); }
            @Override protected void applyValue() { apply.accept(value); }
            @Override public void renderWidget(DrawContext c, int mx, int my, float delta) {
                int knob = getX() + (int) (value * (getWidth() - 5));
                c.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), PANEL);
                c.fill(getX(), getY() + getHeight() - 3, knob, getY() + getHeight(), VIOLET);
                c.fill(knob, getY(), knob + 5, getY() + getHeight(), LIGHT);
                c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, getMessage(),
                        getX() + getWidth() / 2, getY() + 4, TEXT);
            }
        };
    }
}
