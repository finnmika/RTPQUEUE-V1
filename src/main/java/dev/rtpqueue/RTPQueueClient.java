package dev.rtpqueue;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.text.Style;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.stream.Collectors;

public final class RTPQueueClient implements ClientModInitializer {
    private static final Pattern OPPONENT_MESSAGE = Pattern.compile("(?i)GEGNER\\s+GEFUNDEN\\s*:\\s*(\\.?[A-Za-z0-9_]{3,16})");
    private static KeyBinding toggleKey, menuKey, ahSellKey;
    private static int invseePreviousSyncId = -1;
    private static final Set<Identifier> selectedItems = new LinkedHashSet<>();
    private static final Set<Identifier> favoriteItems = new LinkedHashSet<>();
    private static final java.util.Map<Identifier, Integer> minimumItemCounts = new java.util.LinkedHashMap<>();
    private static final Path SETTINGS_FILE = FabricLoader.getInstance().getConfigDir().resolve("rtpqueue-items.properties");
    private static final List<String> scannedNames = new ArrayList<>();
    private static final java.util.Map<String, Integer> scannedNameCounts = new java.util.LinkedHashMap<>();
    private static final java.util.Map<String, Boolean> scannedNameResults = new java.util.LinkedHashMap<>();
    private static final Set<String> blacklistedNames = new LinkedHashSet<>();
    private static boolean running, waitingForInventory, inventoryWasOpened, queueMenuClicked, awaitingOpponentUnavailable, restartQueued;
    private static String currentOpponent = "";
    private static int waitTicks;

    @Override
    public void onInitializeClient() {
        loadItemSettings();
        OverlaySettings.load();
        AHSellModule.load();
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rtpqueue.toggle",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, KeyBinding.Category.MISC));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rtpqueue.menu",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O, KeyBinding.Category.MISC));
        ahSellKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rtpqueue.ah_sell",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, KeyBinding.Category.MISC));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> onGameMessage(message));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> onGameMessage(message));
        ClientTickEvents.END_CLIENT_TICK.register(RTPQueueClient::onTick);
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> renderOverlay(drawContext));
    }

    // Commands are spaced out to avoid triggering HugoSMP's chat anti-spam.
    private static final int RETRY_TIMEOUT_TICKS = 140;
    // Keep an opened /invsee visible for half a second before scanning/closing it.
    private static final int INVSEE_DISPLAY_TICKS = 10;
    private static int queueCommandDelayTenths = 10;
    private static long queueCommandCooldownMs() { return Math.max(1000L, queueCommandDelayTenths * 100L); }
    private static long lastCommandTimeMs = 0L;
    private static String pendingChatCommand = null;
    private static int additionalQueueCommands = 0;

    private static void onTick(MinecraftClient client) {
        AHSellModule.tick(client);
        while (ahSellKey.wasPressed()) AHSellModule.toggleFromKey(client);
        while (toggleKey.wasPressed()) {
            if (running) stop(client, "Scan gestoppt.");
            else start(client);
        }
        while (menuKey.wasPressed()) if (client.currentScreen == null) client.setScreen(new RTPQueueConfigScreen());
        if (client.player == null || client.world == null) return;
        processPendingChatCommand(client);
        if (!running) return;

        if (inventoryWasOpened) {
            if (waitTicks-- > 0) return;
            if (containsSelectedItem(client)) {
                markScanResult(currentOpponent, true);
                running = false;
                inventoryWasOpened = false;
                waitingForInventory = false;
                awaitingOpponentUnavailable = true;
                client.player.sendMessage(Text.literal("RTPQueue: Gesuchtes Item bei " + currentOpponent + " gefunden. Warte auf erneuten RTP-Beitritt..."), false);
                return;
            }

            markScanResult(currentOpponent, false);
            client.player.closeHandledScreen();
            inventoryWasOpened = false;
            currentOpponent = "";
            sendQueueCommandTwice(client);
            return;
        }

        if (waitingForInventory) {
            boolean handledMenuOpen = client.currentScreen instanceof HandledScreen<?>
                    && client.player.currentScreenHandler.syncId != 0;

            if (handledMenuOpen && !queueMenuClicked && currentOpponent.isEmpty()) {
                // /rtpqueue opens a chest-like menu. Select the first entry.
                client.interactionManager.clickSlot(
                        client.player.currentScreenHandler.syncId,
                        0,
                        0,
                        SlotActionType.PICKUP,
                        client.player
                );
                queueMenuClicked = true;
                waitTicks = RETRY_TIMEOUT_TICKS;
                return;
            }

            if (handledMenuOpen && !currentOpponent.isEmpty()
                    && client.player.currentScreenHandler.syncId != invseePreviousSyncId) {
                // /invsee opened a target inventory. Inspect it next tick.
                waitingForInventory = false;
                inventoryWasOpened = true;
                waitTicks = INVSEE_DISPLAY_TICKS;
                return;
            }

            if (waitTicks > 0) {
                waitTicks--;
                return;
            }

            // Neither the queue menu nor the requested invsee opened in time.
            // Close any leftover screen and request the next queue entry.
            if (client.currentScreen instanceof HandledScreen<?>) {
                client.player.closeHandledScreen();
            }
            sendQueueCommand(client);
        }
    }

    private static void start(MinecraftClient client) {
        start(client, true);
    }

    private static void start(MinecraftClient client, boolean clearScannedNames) {
        if (client.player == null) return;
        if (selectedItems.isEmpty()) {
            client.player.sendMessage(Text.literal("RTPQueue: Wähle zuerst Items im Menü mit O aus."), false);
            return;
        }
        if (clearScannedNames) { scannedNames.clear(); scannedNameCounts.clear(); scannedNameResults.clear(); }
        pendingChatCommand = null;
        additionalQueueCommands = 0;
        currentOpponent = "";
        awaitingOpponentUnavailable = false;
        running = true;
        waitingForInventory = true;
        inventoryWasOpened = false;
        queueMenuClicked = false;
        waitTicks = 0;
        sendQueueCommand(client);
        client.player.sendMessage(Text.literal("RTPQueue: Scan gestartet."), false);
    }

    private static void stop(MinecraftClient client, String reason) {
        running = false;
        pendingChatCommand = null;
        additionalQueueCommands = 0;
        waitingForInventory = false;
        inventoryWasOpened = false;
        queueMenuClicked = false;
        currentOpponent = "";
        awaitingOpponentUnavailable = false;
        waitTicks = 0;
        if (client.player != null) client.player.sendMessage(Text.literal("RTPQueue: " + reason), false);
    }

    private static void sendQueueCommand(MinecraftClient client) {
        if (client.player == null || !running) return;
        waitingForInventory = true;
        inventoryWasOpened = false;
        queueMenuClicked = false;
        currentOpponent = "";
        waitTicks = RETRY_TIMEOUT_TICKS;
        queueChatCommand("rtpqueue");
    }

    // After an unsuccessful inventory scan, request the next queue entry twice.
    // The normal command cooldown still spaces both commands apart.
    private static void sendQueueCommandTwice(MinecraftClient client) {
        sendQueueCommand(client);
        additionalQueueCommands = 1;
    }

    private static void onGameMessage(Text message) {
        String plainMessage = message.getString();
        String normalizedMessage = plainMessage.toLowerCase(java.util.Locale.ROOT);
        boolean opponentUnavailable = normalizedMessage.contains("dein 1vs1-rtp-gegner ist nicht mehr verfügbar")
                || normalizedMessage.contains("dein 1vs1-rtp-gegner ist nicht mehr verfuegbar")
                || normalizedMessage.contains("gegner ist nicht mehr verfügbar")
                || normalizedMessage.contains("gegner ist nicht mehr verfuegbar");
        boolean asksToRejoin = normalizedMessage.contains("joine erneut")
                || normalizedMessage.contains("erneut beitreten");
        if (awaitingOpponentUnavailable && !restartQueued && opponentUnavailable && asksToRejoin) {
            MinecraftClient client = MinecraftClient.getInstance();
            // Claim the restart immediately so CHAT and GAME delivery cannot queue twice.
            awaitingOpponentUnavailable = false;
            restartQueued = true;
            client.execute(() -> {
                if (restartQueued && client.player != null) {
                    // Close the /invsee inventory before starting the next queue attempt.
                    if (client.currentScreen instanceof HandledScreen<?>
                            || client.player.currentScreenHandler.syncId != 0) {
                        client.player.closeHandledScreen();
                    }
                    restartQueued = false;
                    start(client, false);
                } else {
                    restartQueued = false;
                }
            });
            return;
        }
        if (!running || !currentOpponent.isEmpty()) return;
        String name = extractOpponentName(message);
        if (name == null) return;
        final String detectedName = name;
        recordScannedName(detectedName);
        if (isBlacklisted(detectedName)) {
            currentOpponent = detectedName;
            markScanResult(detectedName, false);
            MinecraftClient client = MinecraftClient.getInstance();
            client.execute(() -> {
                if (running && client.player != null && detectedName.equals(currentOpponent)) {
                    client.player.sendMessage(Text.literal("RTPQueue: " + detectedName + " steht auf der Blacklist – übersprungen."), false);
                    sendQueueCommand(client);
                }
            });
            return;
        }
        currentOpponent = detectedName;
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            if (running && client.player != null) {
                waitingForInventory = true;
                queueMenuClicked = true;
                invseePreviousSyncId = client.player.currentScreenHandler.syncId;
                waitTicks = RETRY_TIMEOUT_TICKS;
                queueChatCommand("invsee " + detectedName);
            }
        });
    }

    private static void queueChatCommand(String command) {
        pendingChatCommand = command;
    }

    private static void processPendingChatCommand(MinecraftClient client) {
        if (client.player == null) return;
        long now = System.currentTimeMillis();
        if (pendingChatCommand == null && additionalQueueCommands > 0
                && now - lastCommandTimeMs >= queueCommandCooldownMs()) {
            pendingChatCommand = "rtpqueue";
            additionalQueueCommands--;
        }
        if (pendingChatCommand == null) return;
        String command = pendingChatCommand;
        // The one-second anti-spam pause applies only to /rtpqueue.
        // /invsee is sent immediately and does not start or reset that pause.
        if ("rtpqueue".equalsIgnoreCase(command)
                && now - lastCommandTimeMs < queueCommandCooldownMs()) return;
        pendingChatCommand = null;
        client.player.networkHandler.sendChatCommand(command);
        if ("rtpqueue".equalsIgnoreCase(command)) lastCommandTimeMs = now;
    }

    private static boolean containsSelectedItem(MinecraftClient client) {
        if (client.player == null) return false;
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty()) {
                Identifier itemId = Registries.ITEM.getId(stack.getItem());
                if (selectedItems.contains(itemId) && stack.getCount() >= getMinimumItemCount(itemId)) return true;
            }
        }
        return false;
    }

    private static void renderOverlay(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (running || !scannedNames.isEmpty()) {
            drawPlayerList(context, OverlaySettings.rtpX(), OverlaySettings.rtpY(),
                    OverlaySettings.rtpWidth(), OverlaySettings.rtpHeight());
        }
        AHSellModule.renderOverlay(context, false);
    }

    static void drawPlayerList(DrawContext context, int x, int y, int width, int height) {
        var renderer = MinecraftClient.getInstance().textRenderer;
        float scale = Math.max(0.35f, Math.min(1.0f, Math.min(width / 210.0f, height / 140.0f)));
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x, y);
        context.getMatrices().scale(scale, scale);
        int virtualWidth = Math.round(width / scale), virtualHeight = Math.round(height / scale);
        context.fill(0, 0, virtualWidth, virtualHeight, 0xD90D0B14);
        context.fill(0, 0, virtualWidth, 3, 0xFF9B4DFF);
        context.fill(5, 7, virtualWidth - 5, 22, 0xFF21162F);
        context.drawTextWithShadow(renderer, Text.literal("RTPQUEUE  ·  " + scannedNames.size() + " SPIELER"),
                10, 11, 0xFFD6B5FF);
        int visibleRows = Math.max(0, (virtualHeight - 31) / 12);
        if (scannedNames.isEmpty()) {
            if (visibleRows > 0) context.drawTextWithShadow(renderer,
                    Text.literal(running ? "Warte auf Gegner..." : "Noch keine Spieler gescannt"),
                    10, 29, 0xFFBFA6D8);
            context.getMatrices().popMatrix();
            return;
        }
        for (int i = 0; i < Math.min(visibleRows, scannedNames.size()); i++) {
            String playerName = scannedNames.get(i);
            String key = nameKey(playerName);
            int count = scannedNameCounts.getOrDefault(key, 1);
            Boolean result = scannedNameResults.get(key);
            String label = playerName + (count > 1 ? " x" + count : "");
            int maxTextWidth = Math.max(0, virtualWidth - 40);
            if (renderer.getWidth(label) > maxTextWidth) label = renderer.trimToWidth(label, maxTextWidth);
            int rowY = 29 + i * 12;
            context.drawTextWithShadow(renderer, Text.literal(label), 10, rowY, 0xFFFFFFFF);
            int color = result == null ? 0xFFFFD855 : result ? 0xFF55FF88 : 0xFFFF5566;
            String marker = result == null ? " ..." : result ? " ✓" : " ✕";
            context.drawTextWithShadow(renderer, Text.literal(marker), virtualWidth - 24, rowY, color);
        }
        context.getMatrices().popMatrix();
    }
    private static String extractOpponentName(Text message) {
        String plain = message.getString();
        Matcher marker = Pattern.compile("(?i)GEGNER\\s+GEFUNDEN\\s*:").matcher(plain);
        if (!marker.find()) return null;
        final int markerEnd = marker.end();
        final int[] offset = {0};
        final String[] yellowName = {null};
        message.visit((Style style, String part) -> {
            int start = offset[0];
            int end = start + part.length();
            offset[0] = end;
            if (yellowName[0] != null || end <= markerEnd) return java.util.Optional.empty();
            int from = Math.max(0, markerEnd - start);
            String candidate = part.substring(from);
            int rgb = style.getColor() == null ? -1 : style.getColor().getRgb();
            int red = (rgb >> 16) & 255, green = (rgb >> 8) & 255, blue = rgb & 255;
            boolean yellow = rgb == 0xFFFF55 || (red > 180 && green > 150 && blue < 150 && red >= green);
            if (yellow) yellowName[0] = firstPlayerName(candidate);
            return java.util.Optional.empty();
        }, Style.EMPTY);
        if (yellowName[0] != null) return yellowName[0];
        return firstPlayerName(plain.substring(markerEnd));
    }

    private static String firstPlayerName(String text) {
        if (text == null) return null;
        Matcher name = Pattern.compile("^\\s*[:>»\\-]*\\s*(\\.?[A-Za-z0-9_]{3,16})(?![A-Za-z0-9_])").matcher(text);
        return name.find() ? name.group(1) : null;
    }

    private static String nameKey(String name) {
        return name == null ? "" : (name.startsWith(".") ? name.substring(1) : name).toLowerCase(java.util.Locale.ROOT);
    }

    private static void recordScannedName(String name) {
        String key = nameKey(name);
        scannedNameCounts.merge(key, 1, Integer::sum);
        boolean alreadyListed = scannedNames.stream().anyMatch(existing -> nameKey(existing).equals(key));
        if (!alreadyListed) scannedNames.add(name);
        scannedNameResults.putIfAbsent(key, null);
    }

    private static void markScanResult(String name, boolean found) {
        String key = nameKey(name);
        Boolean previous = scannedNameResults.get(key);
        scannedNameResults.put(key, Boolean.TRUE.equals(previous) || found);
    }

    static int overlayX() { return OverlaySettings.rtpX(); }
    static int overlayY() { return OverlaySettings.rtpY(); }
    static float overlayScale() { return OverlaySettings.rtpWidth() / 210.0f; }
    static int overlayWidth() { return OverlaySettings.rtpWidth(); }
    static int overlayHeight() { return OverlaySettings.rtpHeight(); }
    static void setOverlayPosition(int x, int y) { OverlaySettings.setRtpPosition(x, y); }
    static void setOverlaySize(int width, int height) { OverlaySettings.setRtpSize(width, height); }
    static void changeOverlayScale(float amount) {
        float factor = Math.max(0.5f, Math.min(2.5f, overlayScale() + amount));
        OverlaySettings.setRtpSize(Math.round(210 * factor), Math.round(140 * factor));
    }
    static void resetOverlayScale() { OverlaySettings.setRtpSize(210, 140); }
    static void resetOverlay() { OverlaySettings.resetRtp(); }

    static void startFromMenu() { start(MinecraftClient.getInstance()); }
    static void stopFromMenu() { stop(MinecraftClient.getInstance(), "Scan manuell gestoppt."); }
    static boolean isRunning() { return running; }
    static Text toggleKeyText() { return toggleKey.getBoundKeyLocalizedText(); }
    static void setToggleKey(InputUtil.Key key) { toggleKey.setBoundKey(key); KeyBinding.updateKeysByCode(); MinecraftClient.getInstance().options.write(); }
    static void setMenuKey(InputUtil.Key key) { menuKey.setBoundKey(key); KeyBinding.updateKeysByCode(); MinecraftClient.getInstance().options.write(); }
    static Text menuKeyText() { return menuKey.getBoundKeyLocalizedText(); }
    static Text ahSellKeyText() { return ahSellKey.getBoundKeyLocalizedText(); }
    static void setAHSellKey(InputUtil.Key key) { ahSellKey.setBoundKey(key); KeyBinding.updateKeysByCode(); MinecraftClient.getInstance().options.write(); }
    static Set<Identifier> selectedItems() { return selectedItems; }
    static Set<Identifier> favoriteItems() { return favoriteItems; }

    static int getMinimumItemCount(Identifier id) { return Math.max(1, minimumItemCounts.getOrDefault(id, 1)); }

    static void changeMinimumItemCount(Identifier id, int delta) {
        Item item = Registries.ITEM.get(id);
        if (item == null || item.getDefaultStack().getMaxCount() <= 1) return;
        int max = item.getDefaultStack().getMaxCount();
        int next = Math.max(1, Math.min(max, getMinimumItemCount(id) + delta));
        minimumItemCounts.put(id, next);
        saveItemSettings();
    }

    static void toggleSelectedItem(Identifier id) {
        if (!selectedItems.remove(id)) selectedItems.add(id);
        saveItemSettings();
    }

    static void toggleFavoriteItem(Identifier id) {
        if (!favoriteItems.remove(id)) favoriteItems.add(id);
        saveItemSettings();
    }

    private static void loadItemSettings() {
        if (!Files.exists(SETTINGS_FILE)) return;
        try {
            for (String line : Files.readAllLines(SETTINGS_FILE)) {
                if (line.startsWith("selected=")) parseIds(line.substring(9), selectedItems);
                else if (line.startsWith("favorites=")) parseIds(line.substring(10), favoriteItems);
                else if (line.startsWith("minimums=")) parseMinimumCounts(line.substring(9));
                else if (line.startsWith("blacklist=")) parseBlacklist(line.substring(10));
                else if (line.startsWith("queueDelay=")) {
                    try { queueCommandDelayTenths = Math.max(0, Math.min(20, (int) Math.round(Double.parseDouble(line.substring(11).trim()) * 10.0))); }
                    catch (NumberFormatException ignored) { queueCommandDelayTenths = 10; }
                }
            }
        } catch (IOException exception) {
            System.err.println("RTPQueue: Item-Einstellungen konnten nicht geladen werden: " + exception.getMessage());
        }
    }

    private static void parseIds(String value, Set<Identifier> target) {
        if (value.isBlank()) return;
        for (String raw : value.split(",")) {
            Identifier id = Identifier.tryParse(raw.trim());
            if (id != null && Registries.ITEM.containsId(id)) target.add(id);
        }
    }

    private static void parseBlacklist(String value) {
        if (value.isBlank()) return;
        for (String name : value.split(",")) {
            String normalized = normalizePlayerName(name);
            if (normalized != null) blacklistedNames.add(normalized);
        }
    }

    private static String normalizePlayerName(String name) {
        if (name == null) return null;
        String value = name.trim();
        if (value.startsWith(".")) value = value.substring(1);
        if (!value.matches("[A-Za-z0-9_]{3,16}")) return null;
        return value.toLowerCase(java.util.Locale.ROOT);
    }

    static Set<String> blacklistedNames() { return blacklistedNames; }

    static double queueCommandDelaySeconds() { return queueCommandDelayTenths / 10.0; }

    static void setQueueCommandDelay(double seconds) {
        queueCommandDelayTenths = Math.max(0, Math.min(20, (int) Math.round(seconds * 10.0)));
        saveItemSettings();
    }

    static boolean addBlacklistedName(String name) {
        String normalized = normalizePlayerName(name);
        if (normalized == null || !blacklistedNames.add(normalized)) return false;
        saveItemSettings();
        return true;
    }

    static void removeBlacklistedName(String name) {
        String normalized = normalizePlayerName(name);
        if (normalized != null && blacklistedNames.remove(normalized)) saveItemSettings();
    }

    static boolean isBlacklisted(String name) {
        String normalized = normalizePlayerName(name);
        return normalized != null && blacklistedNames.contains(normalized);
    }

    private static void parseMinimumCounts(String value) {
        if (value.isBlank()) return;
        for (String entry : value.split(",")) {
            String[] parts = entry.split("=", 2);
            if (parts.length != 2) continue;
            Identifier id = Identifier.tryParse(parts[0].trim());
            if (id == null || !Registries.ITEM.containsId(id)) continue;
            try {
                int count = Integer.parseInt(parts[1].trim());
                int max = Registries.ITEM.get(id).getDefaultStack().getMaxCount();
                if (max > 1) minimumItemCounts.put(id, Math.max(1, Math.min(max, count)));
            } catch (NumberFormatException ignored) { }
        }
    }

    private static void saveItemSettings() {
        try {
            Files.createDirectories(SETTINGS_FILE.getParent());
            String selected = selectedItems.stream().map(Identifier::toString).collect(Collectors.joining(","));
            String favorites = favoriteItems.stream().map(Identifier::toString).collect(Collectors.joining(","));
            String minimums = minimumItemCounts.entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.joining(","));
            String blacklist = blacklistedNames.stream().collect(Collectors.joining(","));
            Files.writeString(SETTINGS_FILE, "selected=" + selected + System.lineSeparator()
                    + "favorites=" + favorites + System.lineSeparator()
                    + "minimums=" + minimums + System.lineSeparator()
                    + "blacklist=" + blacklist + System.lineSeparator()
                    + "queueDelay=" + queueCommandDelaySeconds() + System.lineSeparator());
        } catch (IOException exception) {
            System.err.println("RTPQueue: Item-Einstellungen konnten nicht gespeichert werden: " + exception.getMessage());
        }
    }
    static List<String> scannedNames() { return scannedNames; }
}