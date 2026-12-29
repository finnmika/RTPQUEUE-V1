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
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.registry.Registries;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.stream.Collectors;

public final class RTPQueueClient implements ClientModInitializer {
    private static final Pattern PLAYER_NAME = Pattern.compile("(?<![A-Za-z0-9_])[A-Za-z0-9_]{3,16}(?![A-Za-z0-9_])");
    private static final int YELLOW = 0xFFFF55;
    private static KeyBinding toggleKey, menuKey;
    private static int invseePreviousSyncId = -1;
    private static final Set<Identifier> selectedItems = new LinkedHashSet<>();
    private static final Set<Identifier> favoriteItems = new LinkedHashSet<>();
    private static final Path SETTINGS_FILE = FabricLoader.getInstance().getConfigDir().resolve("rtpqueue-items.properties");
    private static final List<String> scannedNames = new ArrayList<>();
    private static boolean running, waitingForInventory, inventoryWasOpened, queueMenuClicked, awaitingOpponentUnavailable, restartQueued;
    private static String currentOpponent = "";
    private static int waitTicks;
    private static int overlayOffsetX = 14, overlayOffsetY = 12;
    private static float overlayScale = 1.0f;

    @Override
    public void onInitializeClient() {
        loadItemSettings();
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rtpqueue.toggle",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, KeyBinding.Category.MISC));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rtpqueue.menu",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_O, KeyBinding.Category.MISC));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> onGameMessage(message));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> onGameMessage(message));
        ClientTickEvents.END_CLIENT_TICK.register(RTPQueueClient::onTick);
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> renderOverlay(drawContext));
    }

    // Commands are spaced out to avoid triggering HugoSMP's chat anti-spam.
    private static final int RETRY_TIMEOUT_TICKS = 140;
    private static final long COMMAND_COOLDOWN_MS = 3500L;
    private static long lastCommandTimeMs = 0L;
    private static String pendingChatCommand = null;

    private static void onTick(MinecraftClient client) {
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
                running = false;
                inventoryWasOpened = false;
                waitingForInventory = false;
                awaitingOpponentUnavailable = true;
                client.player.sendMessage(Text.literal("RTPQueue: Gesuchtes Item bei " + currentOpponent + " gefunden. Warte auf erneuten RTP-Beitritt..."), false);
                return;
            }

            client.player.closeHandledScreen();
            inventoryWasOpened = false;
            currentOpponent = "";
            sendQueueCommand(client);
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
                waitTicks = 0;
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
        if (clearScannedNames) scannedNames.clear();
        pendingChatCommand = null;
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

    private static void onGameMessage(Text message) {
        String plainMessage = message.getString();
        boolean opponentUnavailable = plainMessage.toLowerCase().contains("gegner ist nicht mehr verfügbar")
                || plainMessage.toLowerCase().contains("gegner ist nicht mehr verfuegbar");
        boolean asksToRejoin = plainMessage.toLowerCase().contains("joine erneut")
                || plainMessage.toLowerCase().contains("erneut beitreten");
        if (awaitingOpponentUnavailable && !restartQueued && opponentUnavailable && asksToRejoin) {
            MinecraftClient client = MinecraftClient.getInstance();
            // The server can deliver this as a chat message or a game/system message.
            // Claim the restart immediately so receiving it through both events cannot
            // start two queue scans.
            awaitingOpponentUnavailable = false;
            restartQueued = true;
            client.execute(() -> {
                if (restartQueued && client.player != null) {
                    restartQueued = false;
                    start(client, false);
                } else {
                    restartQueued = false;
                }
            });
            return;
        }
        if (!running || !currentOpponent.isEmpty()) return;
        final String[] firstYellowName = {null};
        message.visit((style, part) -> {
            if (firstYellowName[0] == null
                    && style.getColor() != null
                    && style.getColor().getRgb() == YELLOW) {
                Matcher firstMatcher = PLAYER_NAME.matcher(part);
                if (firstMatcher.find()) {
                    String candidate = firstMatcher.group();
                    if (!isChatNoise(candidate)) firstYellowName[0] = candidate;
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (firstYellowName[0] == null) return;
        String name = firstYellowName[0];
        final String detectedName = name;
        currentOpponent = detectedName;
        if (!scannedNames.contains(detectedName)) scannedNames.add(detectedName);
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

    private static boolean isChatNoise(String value) {
        return value.equalsIgnoreCase("RTPQUEUE")
                || value.equalsIgnoreCase("Queue")
                || value.equalsIgnoreCase("HugoSMP")
                || value.equalsIgnoreCase("Gegner")
                || value.equalsIgnoreCase("Dein")
                || value.equalsIgnoreCase("Bitte")
                || value.equalsIgnoreCase("joine")
                || value.equalsIgnoreCase("erneut");
    }

    private static void queueChatCommand(String command) {
        pendingChatCommand = command;
    }

    private static void processPendingChatCommand(MinecraftClient client) {
        if (pendingChatCommand == null || client.player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastCommandTimeMs < COMMAND_COOLDOWN_MS) return;
        String command = pendingChatCommand;
        pendingChatCommand = null;
        client.player.networkHandler.sendChatCommand(command);
        lastCommandTimeMs = now;
    }

    private static boolean containsSelectedItem(MinecraftClient client) {
        if (client.player == null) return false;
        for (var slot : client.player.currentScreenHandler.slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty() && selectedItems.contains(Registries.ITEM.getId(stack.getItem()))) return true;
        }
        return false;
    }

    private static void renderOverlay(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || scannedNames.isEmpty()) return;
        // Keep the list in the upper-left corner so it is always easy to spot.
        int x = 8 + overlayOffsetX;
        int y = 8 + overlayOffsetY;
        drawPlayerList(context, x, y);
    }

    static void drawPlayerList(DrawContext context, int x, int y) {
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate((float) x, (float) y);
        matrices.scale(overlayScale, overlayScale);
        var renderer = MinecraftClient.getInstance().textRenderer;
        int maxWidth = renderer.getWidth("RTPQueue - " + scannedNames.size() + " Spieler");
        for (String name : scannedNames) maxWidth = Math.max(maxWidth, renderer.getWidth(name));
        int panelHeight = 8 + (scannedNames.size() + 1) * 10;
        context.fill(0, 0, maxWidth + 12, panelHeight, 0xB8000000);
        context.drawText(renderer, Text.literal("RTPQueue - " + scannedNames.size() + " Spieler"), 6, 4, 0xFFFF55, true);
        int row = 1;
        for (String name : scannedNames) {
            context.drawText(renderer, Text.literal(name), 6, 4 + row++ * 10, 0xFFFFFF, true);
        }
        matrices.popMatrix();
    }

    static int overlayX() { return overlayOffsetX; }
    static int overlayY() { return overlayOffsetY; }
    static float overlayScale() { return overlayScale; }
    static void setOverlayPosition(int x, int y) {
        overlayOffsetX = x;
        overlayOffsetY = y;
    }
    static void changeOverlayScale(float amount) {
        overlayScale = Math.max(0.5f, Math.min(2.5f, overlayScale + amount));
    }
    static void resetOverlayScale() { overlayScale = 1.0f; }

    static void startFromMenu() { start(MinecraftClient.getInstance()); }
    static void stopFromMenu() { stop(MinecraftClient.getInstance(), "Scan manuell gestoppt."); }
    static boolean isRunning() { return running; }
    static Text toggleKeyText() { return toggleKey.getBoundKeyLocalizedText(); }
    static void setToggleKey(InputUtil.Key key) { toggleKey.setBoundKey(key); KeyBinding.updateKeysByCode(); MinecraftClient.getInstance().options.write(); }
    static void setMenuKey(InputUtil.Key key) { menuKey.setBoundKey(key); KeyBinding.updateKeysByCode(); MinecraftClient.getInstance().options.write(); }
    static Text menuKeyText() { return menuKey.getBoundKeyLocalizedText(); }
    static Set<Identifier> selectedItems() { return selectedItems; }
    static Set<Identifier> favoriteItems() { return favoriteItems; }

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

    private static void saveItemSettings() {
        try {
            Files.createDirectories(SETTINGS_FILE.getParent());
            String selected = selectedItems.stream().map(Identifier::toString).collect(Collectors.joining(","));
            String favorites = favoriteItems.stream().map(Identifier::toString).collect(Collectors.joining(","));
            Files.writeString(SETTINGS_FILE, "selected=" + selected + System.lineSeparator()
                    + "favorites=" + favorites + System.lineSeparator());
        } catch (IOException exception) {
            System.err.println("RTPQueue: Item-Einstellungen konnten nicht gespeichert werden: " + exception.getMessage());
        }
    }
    static List<String> scannedNames() { return scannedNames; }
}