package dev.rtpqueue;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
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
                    + "\nmode=" + mode + "\nmin=" + min + "\nmax=" + max + "\nauto=" + autoPrice + "\nminimumSellPrice=" + minimumSellPrice + "\n");
        } catch (IOException ignored) {}
    }

    static void tick(MinecraftClient client) {
        if (!enabled || client.player == null || client.world == null || ++tick % 5 != 0) return;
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
            long now = System.currentTimeMillis();
            if (now - lastSent >= 2500) {
                client.player.networkHandler.sendChatCommand("ah sell " + price);
                lastSent = now;
            }
            return;
        }

        if (state == 0) {
            if (client.currentScreen instanceof HandledScreen<?>) return;
            if (cachedAutoPrice > 0 && salesSinceRefresh > 0) {
                client.player.networkHandler.sendChatCommand("ah sell " + cachedAutoPrice);
                lastSent = System.currentTimeMillis();
                salesSinceRefresh++;
                client.player.sendMessage(Text.literal("AH Sell: Verkauf " + salesSinceRefresh + "/5 für " + cachedAutoPrice + " $."), false);
                if (salesSinceRefresh >= 5) { cachedAutoPrice = 0; salesSinceRefresh = 0; }
                return;
            }
            client.player.networkHandler.sendChatCommand("ah " + selectedItem.getPath());
            state = 1;
            menuWaitTicks = 100;
            return;
        }

        if (state == 1) {
            if (client.currentScreen instanceof HandledScreen<?> && client.player.currentScreenHandler.syncId != 0) {
                state = 2;
                menuWaitTicks = 8;
                return;
            }
            if (--menuWaitTicks <= 0) {
                client.player.sendMessage(Text.literal("AH Sell: Das AH-Menü wurde nicht geöffnet. Prüfe den Befehl /ah " + selectedItem.getPath() + "."), false);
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
                long nextPrice = Math.max(minimumSellPrice, lowest - 10L);
                client.player.networkHandler.sendChatCommand("ah sell " + nextPrice);
                price = Long.toString(nextPrice);
                salesSinceRefresh++;
                if (salesSinceRefresh >= 5) salesSinceRefresh = 0;
                lastSent = System.currentTimeMillis();
                save();
                client.player.sendMessage(Text.literal("AH Sell: Marktpreis " + lowest + " · Verkaufspreis " + nextPrice + " (mind. " + minimumSellPrice + ") gesendet."), false);
                state = 0;
            } else {
                // Allow the server a little more time to populate the listing menu.
                menuWaitTicks = 4;
                if (++scanAttempts >= 8) {
                    client.player.sendMessage(Text.literal("AH Sell: Kein grüner Angebotspreis im AH-Menü erkannt."), false);
                    state = 0;
                    scanAttempts = 0;
                }
            }
        }
    }

    private static int scanAttempts;

    private static long findLowestGreenPrice(MinecraftClient client) {
        long lowest = Long.MAX_VALUE;
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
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
            if (found > 0) lowest = Math.min(lowest, found);
        }
        return lowest == Long.MAX_VALUE ? -1 : lowest;
    }

    private static void resetAutomation() {
        state = 0;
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
    static int salesUntilRefresh() { return salesSinceRefresh == 0 ? 5 : 5 - salesSinceRefresh; }
    static void toggleFromKey(MinecraftClient client) { toggle(); if (client.player != null) client.player.sendMessage(Text.literal(enabled ? "AH Sell: Verkauf gestartet." : "AH Sell: Verkauf gestoppt."), false); }
    static int mode() { return mode; }
    static void cycleMode() { mode = (mode + 1) % 3; save(); }
    static int min() { return min; }
    static int max() { return max; }
    static void setMin(int v) { min = Math.max(1, Math.min(64, v)); if (max < min) max = min; save(); }
    static void setMax(int v) { max = Math.max(1, Math.min(64, v)); if (min > max) min = max; save(); }
    static boolean enabled() { return enabled; }
    static void toggle() { enabled = !enabled; if (enabled) salesSinceRefresh = 0; resetAutomation(); save(); }
    static boolean auto() { return autoPrice; }
    static void toggleAuto() { autoPrice = !autoPrice; resetAutomation(); save(); }
}
