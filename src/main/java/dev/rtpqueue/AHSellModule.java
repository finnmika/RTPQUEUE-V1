package dev.rtpqueue;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class AHSellModule {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("ah-sell.properties");
    private static Identifier selectedItem;
    private static String price = "1000";
    private static long minimumSellPrice = 1000;
    private static long cachedAutoPrice = 0;
    private static int salesSinceRefresh = 0;
    private static int mode = 0, min = 1, max = 64;
    private static boolean enabled = false, autoPrice = false;
    private static long lastSent = 0;
    private static int sellDelayMs = 1000;
    private static int refreshEverySales = 5;
    private static long lastActionAtMs = 0;
    private static long pendingSellPrice = 0;
    private static int orderStep = 0, orderWaitTicks = 0, orderFirstSlot = -1, orderRetries = 0;
    private static int tick, menuWaitTicks;
    private static int state = 0; // 0 idle, 1 waiting for AH menu, 2 reading listings

    private AHSellModule() {}

    static void load() {
        if (!Files.exists(FILE)) return;
        try {
            for (String l : Files.readAllLines(FILE)) {
                if (l.startsWith("item=")) selectedItem = Identifier.tryParse(l.substring(5));
                else if (l.startsWith("price=")) price = l.substring(6);
                else if (l.startsWith("mode=")) mode = parse(l.substring(5), 0, 2, 0);
                else if (l.startsWith("min=")) min = parse(l.substring(4), 1, 64, 1);
                else if (l.startsWith("max=")) max = parse(l.substring(4), 1, 64, 64);
                else if (l.startsWith("auto=")) autoPrice = Boolean.parseBoolean(l.substring(5));
                else if (l.startsWith("minimumSellPrice=")) minimumSellPrice = parseLong(l.substring(17), 1, Long.MAX_VALUE, 1000);
                else if (l.startsWith("sellDelayMs=")) sellDelayMs = parse(l.substring(12), 100, 5000, 1000);
                else if (l.startsWith("refreshEverySales=")) refreshEverySales = parse(l.substring(18), 1, 10, 5);
            }
        } catch (IOException ignored) {}
    }

    private static long parseLong(String s, long lo, long hi, long fallback) { try { return Math.max(lo, Math.min(hi, Long.parseLong(s.trim()))); } catch (Exception e) { return fallback; } }

    private static int parse(String s, int lo, int hi, int fallback) {
        try { return Math.max(lo, Math.min(hi, Integer.parseInt(s.trim()))); }
        catch (Exception e) { return fallback; }
    }

    static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, "item=" + (selectedItem == null ? "" : selectedItem) + "\nprice=" + price
                    + "\nmode=" + mode + "\nmin=" + min + "\nmax=" + max + "\nauto=" + autoPrice + "\nminimumSellPrice=" + minimumSellPrice
                    + "\nsellDelayMs=" + sellDelayMs + "\nrefreshEverySales=" + refreshEverySales + "\n");
        } catch (IOException ignored) {}
    }

    static void tick(MinecraftClient client) {
        if (!enabled || client.player == null || client.world == null || ++tick % 2 != 0) return;

        if (isCobwebSelected()) {
            if (orderStep > 0) {
                handleOrderRefill(client);
                return;
            }
            if (!isSelectedItemInMainHand(client)) {
                if (client.currentScreen instanceof HandledScreen<?>) return;
                if (selectCobwebFromInventory(client)) return;
                if (client.currentScreen == null && canPerformAction()) {
                    if (performCommand(client, "order")) {
                        orderStep = 1;
                        orderWaitTicks = 100;
                        client.player.sendMessage(Text.literal("AH Sell: Keine Cobwebs mehr in der Hand – /order wird abgeholt."), false);
                    }
                }
                return;
            }
        } else if (!isSelectedItemInMainHand(client)) {
            resetAutomation();
            return;
        }

        ItemStack held = client.player.getMainHandStack();
        if (selectedItem == null || held.isEmpty() || !Registries.ITEM.getId(held.getItem()).equals(selectedItem)) {
            resetAutomation();
            return;
        }
        int count = held.getCount();
        boolean valid = mode == 0 ? count == min : mode == 1 ? count >= min : count >= min && count <= max;
        if (!valid) { resetAutomation(); return; }

        if (!autoPrice) {
            if (price.isBlank() || !price.matches("[0-9]+")) return;
            if (canPerformAction() && performCommand(client, "ah sell " + price)) {
                client.player.sendMessage(Text.literal("AH Sell: Verkaufsbefehl gesendet."), false);
            }
            return;
        }

        if (state == 0) {
            if (client.currentScreen instanceof HandledScreen<?>) return;
            if (cachedAutoPrice > 0 && salesSinceRefresh > 0) {
                if (!canPerformAction()) return;
                if (performCommand(client, "ah sell " + cachedAutoPrice)) {
                    salesSinceRefresh++;
                    client.player.sendMessage(Text.literal("AH Sell: Verkaufsbefehl " + salesSinceRefresh + "/" + refreshEverySales
                            + " für " + cachedAutoPrice + " $ gesendet."), false);
                    if (salesSinceRefresh >= refreshEverySales) {
                        cachedAutoPrice = 0;
                        salesSinceRefresh = 0;
                    }
                }
                return;
            }
            if (canPerformAction() && performCommand(client, "ah " + selectedItem.getPath())) {
                state = 1;
                menuWaitTicks = 100;
            }
            return;
        }

        if (state == 1) {
            if (client.currentScreen instanceof HandledScreen<?> && client.player.currentScreenHandler.syncId != 0) {
                state = 2;
                menuWaitTicks = 8;
                return;
            }
            if (--menuWaitTicks <= 0) {
                client.player.sendMessage(Text.literal("AH Sell: Das AH-Menü wurde nicht geöffnet. Prüfe /ah " + selectedItem.getPath() + "."), false);
                state = 0;
            }
            return;
        }

        if (state == 2) {
            if (!(client.currentScreen instanceof HandledScreen<?>) || client.player.currentScreenHandler.syncId == 0) {
                state = 0;
                return;
            }
            if (--menuWaitTicks > 0) return;
            long lowest = findLowestGreenPrice(client);
            if (lowest > 0) {
                client.player.closeHandledScreen();
                pendingSellPrice = Math.max(minimumSellPrice, lowest - 10L);
                state = 3;
                return;
            }
            menuWaitTicks = 4;
            if (++scanAttempts >= 8) {
                client.player.sendMessage(Text.literal("AH Sell: Kein grüner Angebotspreis im AH-Menü erkannt."), false);
                state = 0;
                scanAttempts = 0;
            }
            return;
        }

        if (state == 3 && pendingSellPrice > 0 && canPerformAction()) {
            long sendPrice = pendingSellPrice;
            if (performCommand(client, "ah sell " + sendPrice)) {
                cachedAutoPrice = sendPrice;
                salesSinceRefresh = 1;
                price = Long.toString(sendPrice);
                save();
                client.player.sendMessage(Text.literal("AH Sell: Marktpreis erkannt · Verkaufspreis " + sendPrice
                        + " $ (mind. " + minimumSellPrice + ") gesendet."), false);
                pendingSellPrice = 0;
                state = 0;
                if (salesSinceRefresh >= refreshEverySales) {
                    cachedAutoPrice = 0;
                    salesSinceRefresh = 0;
                }
            }
        }
    }

    private static boolean isCobwebSelected() {
        return selectedItem != null && selectedItem.equals(Identifier.of("minecraft", "cobweb"));
    }

    private static boolean isSelectedItemInMainHand(MinecraftClient client) {
        if (client.player == null || selectedItem == null) return false;
        ItemStack held = client.player.getMainHandStack();
        return !held.isEmpty() && Registries.ITEM.getId(held.getItem()).equals(selectedItem);
    }

    private static boolean canPerformAction() {
        return System.currentTimeMillis() - lastActionAtMs >= sellDelayMs;
    }

    // Keep every AH/order chat command at least one second apart to reduce server anti-spam kicks.
    private static boolean canSendCommand() {
        return System.currentTimeMillis() - lastActionAtMs >= Math.max(1000, sellDelayMs);
    }

    private static boolean performCommand(MinecraftClient client, String command) {
        if (client.player == null || !canSendCommand()) return false;
        client.player.networkHandler.sendChatCommand(command);
        lastActionAtMs = System.currentTimeMillis();
        lastSent = lastActionAtMs;
        return true;
    }

    private static boolean selectCobwebFromInventory(MinecraftClient client) {
        var inventory = client.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && Registries.ITEM.getId(stack.getItem()).equals(Identifier.of("minecraft", "cobweb"))) {
                inventory.setSelectedSlot(i);
                return true;
            }
        }
        for (int i = 9; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty() || !Registries.ITEM.getId(stack.getItem()).equals(Identifier.of("minecraft", "cobweb"))) continue;
            if (!canPerformAction()) return true;
            for (var slot : client.player.currentScreenHandler.slots) {
                if (slot.inventory == inventory && slot.getIndex() == i) {
                    client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId, slot.id, 0, SlotActionType.SWAP, client.player);
                    inventory.setSelectedSlot(0);
                    lastActionAtMs = System.currentTimeMillis();
                    return true;
                }
            }
        }
        return false;
    }

    private static void handleOrderRefill(MinecraftClient client) {
        if (orderWaitTicks > 0) orderWaitTicks--;
        if (orderStep == 1) {
            if (client.currentScreen instanceof HandledScreen<?> && client.player.currentScreenHandler.syncId != 0) {
                orderStep = 2;
                orderWaitTicks = 8;
            } else if (orderWaitTicks <= 0) {
                retryOrder(client, "Das /order-Menü wurde nicht geöffnet.");
            }
            return;
        }
        if (orderStep == 6) {
            if (selectCobwebFromInventory(client)) {
                if (isSelectedItemInMainHand(client)) {
                    if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
                    orderStep = 0;
                    orderRetries = 0;
                    resetAutomation();
                    client.player.sendMessage(Text.literal("AH Sell: Cobwebs abgeholt – Verkauf läuft weiter."), false);
                }
                return;
            }
            if (orderWaitTicks <= 0) retryOrder(client, "Nach dem Abholen wurden keine Cobwebs im Inventar gefunden.");
            return;
        }
        if (!(client.currentScreen instanceof HandledScreen<?>) || client.player.currentScreenHandler.syncId == 0) {
            if (orderWaitTicks <= 0) retryOrder(client, "Das Order-Menü wurde geschlossen.");
            return;
        }
        if (orderWaitTicks > 0) return;
        if (!canPerformAction()) return;

        int slotId = -1;
        switch (orderStep) {
            case 2 -> {
                slotId = findMenuSlotByName(client, "Deine Orders");
                if (slotId >= 0) {
                    clickOrderSlot(client, slotId, 3);
                    orderFirstSlot = slotId;
                    return;
                }
            }
            case 3 -> {
                // Some order menus already show the selected item after the first click.
                // If it is present, skip the redundant second click and continue to the chest.
                if (isSelectedOrderItemVisible(client)) {
                    orderStep = 4;
                    orderWaitTicks = 4;
                    return;
                }
                slotId = findMenuSlotByName(client, "Deine Orders");
                if (slotId < 0) slotId = orderFirstSlot;
                if (slotId >= 0 && slotId < client.player.currentScreenHandler.slots.size()) {
                    clickOrderSlot(client, slotId, 4);
                    return;
                }
            }
            case 4 -> {
                slotId = firstContainerSlot(client);
                if (slotId >= 0) { clickOrderSlot(client, slotId, 5); return; }
            }
            case 5 -> {
                slotId = findMenuSlotByName(client, "Abholseiten");
                if (slotId >= 0) { clickOrderSlot(client, slotId, 7); return; }
            }
            case 7 -> {
                slotId = findMenuSlotByName(client, "Ganze Seite droppen");
                if (slotId >= 0) {
                    // Let the server process the dropper click before closing the menu.
                    clickOrderSlot(client, slotId, 8);
                    return;
                }
            }
            case 8 -> {
                if (client.currentScreen instanceof HandledScreen<?>) {
                    client.player.closeHandledScreen();
                }
                orderStep = 6;
                orderWaitTicks = 100;
                return;
            }
        }
        if (orderWaitTicks <= 0) retryOrder(client, "Order-Menüpunkt nicht gefunden (Schritt " + orderStep + ").");
    }

    private static boolean isSelectedOrderItemVisible(MinecraftClient client) {
        if (selectedItem == null || client.player == null) return false;
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty() && Registries.ITEM.getId(stack.getItem()).equals(selectedItem)) return true;
        }
        return false;
    }

    private static int findMenuSlotByName(MinecraftClient client, String expected) {
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty() && stack.getName().getString().trim().toLowerCase(java.util.Locale.ROOT).contains(expected.toLowerCase(java.util.Locale.ROOT))) return slot.id;
        }
        return -1;
    }

    private static int firstContainerSlot(MinecraftClient client) {
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory != client.player.getInventory()) return slot.id;
        }
        return -1;
    }

    private static void clickOrderSlot(MinecraftClient client, int slotId, int nextStep) {
        client.interactionManager.clickSlot(client.player.currentScreenHandler.syncId, slotId, 0, SlotActionType.PICKUP, client.player);
        lastActionAtMs = System.currentTimeMillis();
        orderStep = nextStep;
        orderWaitTicks = 4;
    }

    private static void retryOrder(MinecraftClient client, String reason) {
        if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
        orderStep = 0;
        orderWaitTicks = 0;
        orderFirstSlot = -1;
        if (orderRetries++ < 2 && canPerformAction()) {
            if (performCommand(client, "order")) {
                orderStep = 1;
                orderWaitTicks = 100;
                return;
            }
        }
        orderRetries = 0;
        client.player.sendMessage(Text.literal("AH Sell: " + reason + " Bitte /order prüfen."), false);
    }

    private static int scanAttempts;

    private static long findLowestGreenPrice(MinecraftClient client) {
        if (selectedItem == null) return -1;
        long lowest = Long.MAX_VALUE;
        long finniPrice = Long.MAX_VALUE;
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            // Only compare actual listings of the item currently being sold (e.g. cobwebs).
            if (stack.isEmpty() || !Registries.ITEM.getId(stack.getItem()).equals(selectedItem)) continue;
            LoreComponent lore = stack.get(DataComponentTypes.LORE);
            if (lore == null) continue;
            List<List<Logic.Segment>> lines = new ArrayList<>();
            for (Text line : lore.lines()) {
                List<Logic.Segment> segments = new ArrayList<>();
                line.visit((Style style, String part) -> {
                    int color = style.getColor() == null ? 0xFFFFFF : style.getColor().getRgb();
                    segments.add(new Logic.Segment(part, color));
                    return Optional.empty();
                }, Style.EMPTY);
                lines.add(segments);
            }
            long found = Logic.greenPrice(lines);
            if (found > 0) {
                StringBuilder listingText = new StringBuilder();
                for (List<Logic.Segment> line : lines) {
                    for (Logic.Segment segment : line) listingText.append(segment.text()).append(' ');
                }
                // If Finni0512 owns this listing, match that exact price instead of undercutting it.
                if (listingText.toString().toLowerCase(java.util.Locale.ROOT).contains("finni0512")) {
                    finniPrice = Math.min(finniPrice, found);
                }
                lowest = Math.min(lowest, found);
            }
        }
        // Match Finni0512's exact listed price when one of their listings is present.
        if (finniPrice != Long.MAX_VALUE) return finniPrice;
        return lowest == Long.MAX_VALUE ? -1 : lowest;
    }

    static void renderOverlay(DrawContext context, boolean forcePreview) {
        if (!forcePreview && !enabled) return;
        int x = OverlaySettings.ahX(), y = OverlaySettings.ahY();
        int w = OverlaySettings.ahWidth(), h = OverlaySettings.ahHeight();
        float scale = Math.max(0.35f, Math.min(1.0f, Math.min(w / 230.0f, h / 76.0f)));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(scale, scale);
        int virtualWidth = Math.round(w / scale), virtualHeight = Math.round(h / scale);
        var renderer = MinecraftClient.getInstance().textRenderer;
        context.fill(0, 0, virtualWidth, virtualHeight, 0xE90D0B14);
        context.fill(0, 0, virtualWidth, 3, 0xFF9B4DFF);
        context.fill(5, 7, virtualWidth - 5, 22, 0xFF21162F);
        context.drawTextWithShadow(renderer, Text.literal("AH SELL  ·  " + (enabled ? "AKTIV" : "VORSCHAU")),
                10, 11, enabled ? 0xFF55FF88 : 0xFFD6B5FF);
        if (virtualHeight > 38) context.drawTextWithShadow(renderer,
                Text.literal("Item: " + itemName()), 10, 29, 0xFFFFFFFF);
        if (virtualHeight > 50) context.drawTextWithShadow(renderer,
                Text.literal("Tempo: " + String.format(java.util.Locale.ROOT, "%.1f", sellDelaySeconds()) + " s"),
                10, 41, 0xFFBFA6D8);
        if (virtualHeight > 62) context.drawTextWithShadow(renderer,
                Text.literal(autoPrice ? "Preis: AUTO · Mindestpreis " + minimumSellPrice : "Preis: MANUELL"),
                10, 53, 0xFFFFD855);
        if (virtualHeight > 74) context.drawTextWithShadow(renderer,
                Text.literal("Prüfung: alle " + refreshEverySales + " Verkäufe"), 10, 65, 0xFFBFA6D8);
        context.getMatrices().popMatrix();
    }
    private static void resetAutomation() {
        state = 0;
        pendingSellPrice = 0;
        menuWaitTicks = 0;
        scanAttempts = 0;
        cachedAutoPrice = 0;
        salesSinceRefresh = 0;
    }

    static void setItem(Identifier id) { selectedItem = id; resetAutomation(); save(); }
    static String itemName() { return selectedItem == null ? "Kein Item gewählt" : new ItemStack(Registries.ITEM.get(selectedItem)).getName().getString(); }
    static String price() { return price; }
    static void setPrice(String p) { if (p != null && p.matches("[0-9]{0,16}")) price = p; save(); }
    static String minimumSellPrice() { return Long.toString(minimumSellPrice); }
    static void setMinimumSellPrice(String p) { if (p != null && p.matches("[0-9]{1,16}")) { try { minimumSellPrice = Math.max(1, Long.parseLong(p)); cachedAutoPrice = 0; salesSinceRefresh = 0; save(); } catch (NumberFormatException ignored) {} } }
    static int salesUntilRefresh() { return Math.max(0, refreshEverySales - salesSinceRefresh); }
    static int refreshEverySales() { return refreshEverySales; }
    static void setRefreshEverySales(int value) { refreshEverySales = Math.max(1, Math.min(10, value)); if (salesSinceRefresh >= refreshEverySales) { cachedAutoPrice = 0; salesSinceRefresh = 0; } save(); }
    static double sellDelaySeconds() { return sellDelayMs / 1000.0; }
    static void setSellDelaySeconds(double seconds) { sellDelayMs = Math.max(100, Math.min(5000, (int)Math.round(seconds * 1000.0))); save(); }
    static void toggleFromKey(MinecraftClient client) { toggle(); if (client.player != null) client.player.sendMessage(Text.literal(enabled ? "AH Sell: Verkauf gestartet." : "AH Sell: Verkauf gestoppt."), false); }
    static int mode() { return mode; }
    static void cycleMode() { mode = (mode + 1) % 3; save(); }
    static int min() { return min; }
    static int max() { return max; }
    static void setMin(int v) { min = Math.max(1, Math.min(64, v)); if (max < min) max = min; save(); }
    static void setMax(int v) { max = Math.max(1, Math.min(64, v)); if (min > max) min = max; save(); }
    static boolean enabled() { return enabled; }
    static void toggle() { enabled = !enabled; if (enabled) salesSinceRefresh = 0; orderStep = 0; orderRetries = 0; resetAutomation(); save(); }
    static boolean auto() { return autoPrice; }
    static void toggleAuto() { autoPrice = !autoPrice; resetAutomation(); save(); }
}
