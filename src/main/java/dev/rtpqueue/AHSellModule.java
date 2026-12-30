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
            }
        } catch (IOException ignored) {}
    }

    private static int parse(String s, int lo, int hi, int fallback) {
        try { return Math.max(lo, Math.min(hi, Integer.parseInt(s.trim()))); }
        catch (Exception e) { return fallback; }
    }

    static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, "item=" + (selectedItem == null ? "" : selectedItem) + "\nprice=" + price
                    + "\nmode=" + mode + "\nmin=" + min + "\nmax=" + max + "\nauto=" + autoPrice + "\n");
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
                client.player.networkHandler.sendChatCommand("ah sell " + lowest);
                price = Long.toString(lowest);
                lastSent = System.currentTimeMillis();
                save();
                client.player.sendMessage(Text.literal("AH Sell: Günstigsten grünen Preis erkannt: " + lowest + " – Verkaufsbefehl gesendet."), false);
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
    }

    static void setItem(Identifier id) { selectedItem = id; resetAutomation(); save(); }
    static String itemName() { return selectedItem == null ? "Kein Item gewählt" : new ItemStack(Registries.ITEM.get(selectedItem)).getName().getString(); }
    static String price() { return price; }
    static void setPrice(String p) { price = p; save(); }
    static int mode() { return mode; }
    static void cycleMode() { mode = (mode + 1) % 3; save(); }
    static int min() { return min; }
    static int max() { return max; }
    static void setMin(int v) { min = Math.max(1, Math.min(64, v)); if (max < min) max = min; save(); }
    static void setMax(int v) { max = Math.max(1, Math.min(64, v)); if (min > max) min = max; save(); }
    static boolean enabled() { return enabled; }
    static void toggle() { enabled = !enabled; resetAutomation(); save(); }
    static boolean auto() { return autoPrice; }
    static void toggleAuto() { autoPrice = !autoPrice; resetAutomation(); save(); }
}
