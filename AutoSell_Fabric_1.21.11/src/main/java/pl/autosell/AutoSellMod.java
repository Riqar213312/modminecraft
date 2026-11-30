package pl.autosell;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class AutoSellMod implements ClientModInitializer {
    private static final int EXPECTED_GUI_ROWS = 5;
    private static final int GUI_SLOT_COUNT = EXPECTED_GUI_ROWS * 9;
    private static final int GUI_WAIT_TIMEOUT_TICKS = 100;
    private static final int BUTTON_WAIT_TIMEOUT_TICKS = 100;

    private enum State {
        IDLE,
        WAITING_FOR_GUI,
        MOVING_ITEMS,
        WAITING_FOR_CONFIRM_BUTTON,
        WAITING_FOR_CLOSE
    }

    private boolean enabled;
    private State state = State.IDLE;
    private int delayTicks;
    private int timeoutTicks;
    private Item customTargetItem;

    @Override
    public void onInitializeClient() {
        registerCommands();
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(
                ClientCommandManager.literal("sellanie")
                    .then(ClientCommandManager.argument("tryb", StringArgumentType.word())
                        .suggests((context, builder) -> {
                            builder.suggest("ON");
                            builder.suggest("OFF");
                            builder.suggest("ustaw");
                            return builder.buildFuture();
                        })
                        .executes(context -> {
                            String mode = StringArgumentType.getString(context, "tryb")
                                .toUpperCase(java.util.Locale.ROOT);
                            ClientPlayerEntity player = MinecraftClient.getInstance().player;
                            if (player == null) return 0;

                            switch (mode) {
                                case "ON" -> {
                                    enabled = true;
                                    resetState();
                                    info(player, "Automatyczna sprzedaż WŁĄCZONA.");
                                    if (customTargetItem == null) {
                                        info(player, "Weź niebieskie jajko do ręki i wpisz /sellanie ustaw.");
                                    }
                                }
                                case "OFF" -> {
                                    enabled = false;
                                    resetState();
                                    info(player, "Automatyczna sprzedaż WYŁĄCZONA.");
                                }
                                case "USTAW" -> {
                                    ItemStack held = player.getMainHandStack();
                                    if (held.isEmpty()) {
                                        info(player, "Najpierw weź docelowe jajko do głównej ręki.");
                                    } else {
                                        customTargetItem = held.getItem();
                                        Identifier id = Registries.ITEM.getId(customTargetItem);
                                        info(player, "Ustawiono przedmiot: " + held.getName().getString()
                                            + " (" + id + ").");
                                    }
                                }
                                default -> info(player, "Użycie: /sellanie ON, /sellanie OFF lub /sellanie ustaw.");
                            }
                            return 1;
                        })
                    )
            )
        );
    }

    private void onClientTick(MinecraftClient client) {
        if (!enabled || client.player == null || client.world == null) return;

        if (delayTicks > 0) {
            delayTicks--;
            return;
        }

        try {
            switch (state) {
                case IDLE -> handleIdle(client);
                case WAITING_FOR_GUI -> handleWaitingForGui(client);
                case MOVING_ITEMS -> handleMovingItems(client);
                case WAITING_FOR_CONFIRM_BUTTON -> handleWaitingForConfirm(client);
                case WAITING_FOR_CLOSE -> handleWaitingForClose(client);
            }
        } catch (RuntimeException exception) {
            info(client.player, "Przerwano automat przez błąd: " + exception.getClass().getSimpleName());
            resetState();
            delayTicks = 20;
        }
    }

    private void handleIdle(MinecraftClient client) {
        if (client.currentScreen != null || client.player.networkHandler == null) return;

        if (customTargetItem == null) {
            // Bez wskazania konkretnego przedmiotu automat nie ryzykuje sprzedaży
            // przypadkowych jajek lub innych przedmiotów.
            return;
        }

        if (isInventoryFull(client.player) && hasTargetItem(client.player)) {
            info(client.player, "Ekwipunek pełny. Wysyłam /sell...");
            client.player.networkHandler.sendChatCommand("sell");
            state = State.WAITING_FOR_GUI;
            timeoutTicks = GUI_WAIT_TIMEOUT_TICKS;
        }
    }

    private void handleWaitingForGui(MinecraftClient client) {
        if (client.currentScreen instanceof GenericContainerScreen screen) {
            GenericContainerScreenHandler handler = screen.getScreenHandler();
            if (handler.getRows() == EXPECTED_GUI_ROWS) {
                state = State.MOVING_ITEMS;
                delayTicks = 4;
                return;
            }

            // Nie próbuj klikać w nieznany układ GUI.
            info(client.player, "Okno /sell ma " + handler.getRows()
                + " rzędów, oczekiwano " + EXPECTED_GUI_ROWS + ". Automat zatrzymany.");
            resetState();
            return;
        }

        if (--timeoutTicks <= 0) {
            info(client.player, "Nie otwarto okna sprzedaży w wyznaczonym czasie.");
            resetState();
            delayTicks = 20;
        }
    }

    private void handleMovingItems(MinecraftClient client) {
        if (!(client.currentScreen instanceof GenericContainerScreen screen)
                || client.interactionManager == null || client.player == null) {
            info(client.player, "Okno sprzedaży zostało zamknięte przed zakończeniem przenoszenia.");
            resetState();
            return;
        }

        GenericContainerScreenHandler handler = screen.getScreenHandler();
        if (handler.getRows() != EXPECTED_GUI_ROWS) {
            resetState();
            return;
        }

        int firstPlayerSlot = GUI_SLOT_COUNT;
        for (int slotId = firstPlayerSlot; slotId < handler.slots.size(); slotId++) {
            Slot slot = handler.slots.get(slotId);
            ItemStack stack = slot.getStack();

            if (!stack.isEmpty() && isTargetItem(stack)) {
                client.interactionManager.clickSlot(
                    handler.syncId,
                    slotId,
                    0,
                    SlotActionType.QUICK_MOVE,
                    client.player
                );
                delayTicks = 3;
                return;
            }
        }

        // Wszystkie pasujące przedmioty opuściły ekwipunek gracza.
        state = State.WAITING_FOR_CONFIRM_BUTTON;
        timeoutTicks = BUTTON_WAIT_TIMEOUT_TICKS;
        delayTicks = 4;
    }

    private void handleWaitingForConfirm(MinecraftClient client) {
        if (!(client.currentScreen instanceof GenericContainerScreen screen)
                || client.interactionManager == null || client.player == null) {
            resetState();
            return;
        }

        GenericContainerScreenHandler handler = screen.getScreenHandler();
        if (handler.getRows() != EXPECTED_GUI_ROWS) {
            resetState();
            return;
        }

        // Nie klikamy papieru na podstawie samego typu przedmiotu.
        // Wymagamy jednoznacznej nazwy przycisku, aby nie kliknąć papieru będącego towarem.
        int buttonSlot = findNamedConfirmPaper(handler);
        if (buttonSlot >= 0) {
            client.interactionManager.clickSlot(
                handler.syncId,
                buttonSlot,
                0,
                SlotActionType.PICKUP,
                client.player
            );
            info(client.player, "Kliknięto rozpoznany papier potwierdzający sprzedaż.");
            state = State.WAITING_FOR_CLOSE;
            timeoutTicks = 100;
            delayTicks = 10;
            return;
        }

        if (--timeoutTicks <= 0) {
            info(client.player,
                "Nie znaleziono jednoznacznego papieru potwierdzającego. "
                + "Nie klikam losowego slotu. Potrzebne zdjęcie GUI /sell.");
            resetState();
            delayTicks = 40;
        }
    }

    private void handleWaitingForClose(MinecraftClient client) {
        if (client.currentScreen == null) {
            info(client.player, "Okno sprzedaży zamknięte. Wracam do monitorowania ekwipunku.");
            resetState();
            return;
        }

        if (--timeoutTicks <= 0) {
            // Nie zamykamy GUI automatycznie. Pozostawiamy je graczowi.
            info(client.player, "Sprzedaż została kliknięta. GUI nadal jest otwarte; "
                + "zamknij je ręcznie, jeśli serwer go nie zamknął.");
            resetState();
            delayTicks = 40;
        }
    }

    private int findNamedConfirmPaper(GenericContainerScreenHandler handler) {
        int found = -1;

        for (int i = 0; i < GUI_SLOT_COUNT && i < handler.slots.size(); i++) {
            ItemStack stack = handler.getSlot(i).getStack();
            if (stack.isEmpty() || !stack.isOf(Items.PAPER)) continue;

            String name = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);
            boolean looksLikeConfirmButton =
                name.contains("sprzed")
                || name.contains("sell")
                || name.contains("zatwier")
                || name.contains("confirm")
                || name.contains("akcept")
                || name.contains("zielon")
                || name.contains("green");

            if (looksLikeConfirmButton) {
                if (found != -1) return -1; // więcej niż jeden kandydat = brak pewności
                found = i;
            }
        }
        return found;
    }

    private boolean isInventoryFull(ClientPlayerEntity player) {
        for (int i = 0; i < 36; i++) {
            if (player.getInventory().getStack(i).isEmpty()) return false;
        }
        return true;
    }

    private boolean hasTargetItem(ClientPlayerEntity player) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty() && isTargetItem(stack)) return true;
        }
        return false;
    }

    private boolean isTargetItem(ItemStack stack) {
        if (customTargetItem != null) {
            return stack.isOf(customTargetItem);
        }

        // Rezerwowy mechanizm: tylko przedmioty, których ID zawiera "egg"
        // i nazwa zawiera "blue" albo "niebiesk".
        String id = Registries.ITEM.getId(stack.getItem()).toString();
        String name = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);
        return id.contains("egg") && (name.contains("blue") || name.contains("niebiesk"));
    }

    private void resetState() {
        state = State.IDLE;
        delayTicks = 0;
        timeoutTicks = 0;
    }

    private void info(ClientPlayerEntity player, String message) {
        if (player != null) {
            player.sendMessage(Text.literal("§8[§bAutoSell§8] §7" + message), false);
        }
    }
}
