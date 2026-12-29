package dev.rtpqueue;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class ItemIndexScreen extends Screen {
    private static final int PAGE_SIZE = 45;
    private final Screen parent;
    private final List<Item> items = new ArrayList<>();
    private int page;

    public ItemIndexScreen(Screen parent) {
        super(Text.literal("RTPQueue - Item-Index"));
        this.parent = parent;
        Registries.ITEM.forEach(items::add);
    }

    @Override
    protected void init() {
        int center = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> page = Math.max(0, page - 1))
                .dimensions(center - 105, height - 30, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), button -> page = Math.min((items.size() - 1) / PAGE_SIZE, page + 1))
                .dimensions(center + 75, height - 30, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), button -> client.setScreen(parent))
                .dimensions(center - 35, height - 30, 70, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Klicke Items zum Auswählen. Grün = ausgewählt."),
                width / 2, 26, 0xAAAAAA);
        int start = page * PAGE_SIZE, columns = 9, cell = 20;
        int originX = width / 2 - (columns * cell) / 2, originY = 48;
        for (int i = 0; i < PAGE_SIZE && start + i < items.size(); i++) {
            Item item = items.get(start + i);
            ItemStack stack = new ItemStack(item);
            int x = originX + (i % columns) * cell, y = originY + (i / columns) * cell;
            Identifier id = Registries.ITEM.getId(item);
            boolean selected = RTPQueueClient.selectedItems().contains(id);
            context.fill(x, y, x + 18, y + 18, selected ? 0xAA208020 : 0xAA202020);
            context.drawItem(stack, x + 1, y + 1);
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18)
                context.drawTooltip(textRenderer, Text.literal(id.toString()), mouseX, mouseY);
        }
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Seite " + (page + 1) + " / " + Math.max(1, (items.size() + PAGE_SIZE - 1) / PAGE_SIZE)
                        + " | Ausgewählt: " + RTPQueueClient.selectedItems().size()),
                width / 2, height - 43, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double mouseX = click.x();
            double mouseY = click.y();
            int columns = 9, cell = 20;
            int originX = width / 2 - (columns * cell) / 2, originY = 48;
            int col = (int) ((mouseX - originX) / cell), row = (int) ((mouseY - originY) / cell);
            if (col >= 0 && col < columns && row >= 0 && row < 5 && mouseX >= originX && mouseY >= originY) {
                int index = page * PAGE_SIZE + row * columns + col;
                if (index < items.size()) {
                    Identifier id = Registries.ITEM.getId(items.get(index));
                    if (!RTPQueueClient.selectedItems().remove(id)) RTPQueueClient.selectedItems().add(id);
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }
}
