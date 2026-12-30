package dev.rtpqueue;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;

public final class ScannedPlayersScreen extends Screen {
    private final Screen parent;
    private int page;

    public ScannedPlayersScreen(Screen parent) {
        super(Text.literal("Gescannte Spieler"));
        this.parent = parent;
    }

    private int rows() { return Math.max(1, (height - 80) / 12); }

    @Override protected void init() {
        int c = width / 2, by = height - 28;
        addDrawableChild(Ui.button(c - 100, by, 42, 18, "←", b -> page = Math.max(0, page - 1)));
        addDrawableChild(Ui.button(c - 54, by, 42, 18, "→", b ->
                page = Math.min(Math.max(0, (RTPQueueClient.scannedNames().size() - 1) / rows()), page + 1)));
        addDrawableChild(Ui.button(c + 2, by, 100, 18, "Zurück", b -> client.setScreen(parent)));
    }

    @Override public void render(DrawContext ctx, int mx, int my, float delta) {
        int c = width / 2;
        Ui.frame(ctx, c - 160, 4, 320, height - 40, "GESCANNTE SPIELER");
        List<String> names = RTPQueueClient.scannedNames();
        for (int i = 0; i < rows() && page * rows() + i < names.size(); i++) {
            String name = names.get(page * rows() + i);
            ctx.drawTextWithShadow(textRenderer, Text.literal(name), c - 140, 32 + i * 12, Ui.TEXT);
        }
        if (names.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Noch niemand gescannt"), c, 40, Ui.MUTED);
        super.render(ctx, mx, my, delta);
    }
}
