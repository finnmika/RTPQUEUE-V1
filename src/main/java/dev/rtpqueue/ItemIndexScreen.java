package dev.rtpqueue;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ItemIndexScreen extends Screen {
    private static final int PAGE_SIZE = 45;
    private final Screen parent;
    private final List<Item> allItems = new ArrayList<>();
    private final List<Item> visibleItems = new ArrayList<>();
    private TextFieldWidget searchField;
    private int page;
    private boolean favoritesOnly;
    private Identifier countItem;

    public ItemIndexScreen(Screen parent) {
        super(Text.literal("RTPQueue - Item-Index"));
        this.parent = parent;
        Registries.ITEM.forEach(allItems::add);
    }

    @Override
    protected void init() {
        int center = width / 2;
        searchField = new TextFieldWidget(textRenderer, center - 100, 43, 200, 18, Text.literal("Suche"));
        searchField.setMaxLength(100);
        searchField.setPlaceholder(Text.literal("Itemname oder ID suchen..."));
        searchField.setChangedListener(value -> {
            page = 0;
            refreshVisibleItems();
        });
        addDrawableChild(searchField);

        addDrawableChild(ButtonWidget.builder(Text.literal("★ Favoriten"), button -> {
            favoritesOnly = !favoritesOnly;
            page = 0;
            refreshVisibleItems();
            button.setMessage(Text.literal(favoritesOnly ? "Alle Items" : "★ Favoriten"));
        }).dimensions(center - 100, height - 30, 85, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), button -> page = Math.max(0, page - 1))
                .dimensions(center - 10, height - 30, 25, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), button ->
                page = Math.min(Math.max(0, (visibleItems.size() - 1) / PAGE_SIZE), page + 1))
                .dimensions(center + 20, height - 30, 25, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), button -> client.setScreen(parent))
                .dimensions(center + 55, height - 30, 45, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("−"), button -> {
            if (countItem != null) RTPQueueClient.changeMinimumItemCount(countItem, -1);
        }).dimensions(center - 82, height - 58, 24, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("+"), button -> {
            if (countItem != null) RTPQueueClient.changeMinimumItemCount(countItem, 1);
        }).dimensions(center + 58, height - 58, 24, 20).build());
        refreshVisibleItems();
    }

    private void refreshVisibleItems() {
        visibleItems.clear();
        String query = searchField == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        for (Item item : allItems) {
            Identifier id = Registries.ITEM.getId(item);
            if (favoritesOnly && !RTPQueueClient.favoriteItems().contains(id)) continue;
            String idText = id.toString().toLowerCase(Locale.ROOT);
            String displayName = new ItemStack(item).getName().getString().toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !idText.contains(query) && !displayName.contains(query)) continue;
            visibleItems.add(item);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Linksklick = auswählen | Rechtsklick = Favorit ★"),
                width / 2, 27, 0xAAAAAA);

        int start = page * PAGE_SIZE, columns = 9, cell = 20;
        int originX = width / 2 - (columns * cell) / 2, originY = 68;
        for (int i = 0; i < PAGE_SIZE && start + i < visibleItems.size(); i++) {
            Item item = visibleItems.get(start + i);
            ItemStack stack = new ItemStack(item);
            int x = originX + (i % columns) * cell, y = originY + (i / columns) * cell;
            Identifier id = Registries.ITEM.getId(item);
            boolean selected = RTPQueueClient.selectedItems().contains(id);
            boolean favorite = RTPQueueClient.favoriteItems().contains(id);
            context.fill(x, y, x + 18, y + 18,
                    selected ? 0xAA208020 : favorite ? 0xAA806020 : 0xAA202020);
            context.drawItem(stack, x + 1, y + 1);
            if (favorite) context.drawText(textRenderer, "★", x + 10, y - 3, 0xFFFF55, true);
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                context.drawTooltip(textRenderer,
                        Text.literal(stack.getName().getString() + " (" + id + ")"
                                + (selected ? " | Ausgewählt" : "")
                                + (favorite ? " | ★ Favorit" : "")), mouseX, mouseY);
            }
        }

        String countSetting = "Mindestmenge: ";
        if (countItem == null) {
            countSetting += "Item im Index auswählen";
        } else {
            Item countTarget = Registries.ITEM.get(countItem);
            int maxCount = countTarget == null ? 1 : countTarget.getDefaultStack().getMaxCount();
            countSetting += maxCount > 1
                    ? RTPQueueClient.getMinimumItemCount(countItem) + " (− / +)"
                    : "nicht stapelbar";
        }
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(countSetting),
                width / 2, height - 53, 0xFFFFFF);

        int pages = Math.max(1, (visibleItems.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Seite " + (page + 1) + " / " + pages
                        + " | Items: " + visibleItems.size()
                        + " | Ausgewählt: " + RTPQueueClient.selectedItems().size()
                        + " | ★ " + RTPQueueClient.favoriteItems().size()),
                width / 2, height - 43, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x(), mouseY = click.y();
        int columns = 9, cell = 20;
        int originX = width / 2 - (columns * cell) / 2, originY = 68;
        int col = (int) ((mouseX - originX) / cell), row = (int) ((mouseY - originY) / cell);
        if ((click.button() == 0 || click.button() == 1)
                && col >= 0 && col < columns && row >= 0 && row < 5
                && mouseX >= originX && mouseY >= originY) {
            int index = page * PAGE_SIZE + row * columns + col;
            if (index < visibleItems.size()) {
                Identifier id = Registries.ITEM.getId(visibleItems.get(index));
                if (click.button() == 0) {
                    RTPQueueClient.toggleSelectedItem(id);
                    countItem = id;
                } else RTPQueueClient.toggleFavoriteItem(id);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }
}
