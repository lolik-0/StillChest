package ru.example.stillchest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public final class StillChestClient implements ClientModInitializer {
    private static final int WAIT_TICKS = 15 * 20;
    private static final int SCREEN_TIMEOUT_TICKS = 100;
    private static final int TARGET_SLOT = 20; // 3rd column of 3rd row, zero-based

    private enum State {
        IDLE, WAITING_STILL, WAITING_FOR_CHEST, DONE, CANCELLED
    }

    private State state = State.IDLE;
    private Vec3d startPosition;
    private int ticks;
    private int screenWaitTicks;

    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> begin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void begin(MinecraftClient client) {
        reset();
        if (client.player == null) {
            state = State.IDLE;
            return;
        }
        startPosition = client.player.getPos();
        ticks = 0;
        state = State.WAITING_STILL;
    }

    private void reset() {
        state = State.IDLE;
        startPosition = null;
        ticks = 0;
        screenWaitTicks = 0;
    }

    private void onTick(MinecraftClient client) {
        if (client.player == null) {
            return;
        }

        if (state == State.WAITING_STILL) {
            ClientPlayerEntity player = client.player;

            // Any actual positional movement permanently cancels this connection's run.
            if (startPosition == null || player.getPos().squaredDistanceTo(startPosition) > 1.0E-6) {
                state = State.CANCELLED;
                return;
            }

            ticks++;
            if (ticks >= WAIT_TICKS) {
                ItemStack held = player.getMainHandStack();
                if (held.isEmpty()) {
                    state = State.CANCELLED;
                    return;
                }

                // Use the item currently held in the main hand (right-click).
                client.interactionManager.interactItem(player, Hand.MAIN_HAND);
                screenWaitTicks = 0;
                state = State.WAITING_FOR_CHEST;
            }
            return;
        }

        if (state == State.WAITING_FOR_CHEST) {
            screenWaitTicks++;

            if (client.currentScreen instanceof GenericContainerScreen
                    && playerHasSixRowContainer(client)) {
                if (client.interactionManager != null) {
                    client.interactionManager.clickSlot(
                            client.player.currentScreenHandler.syncId,
                            TARGET_SLOT,
                            0,
                            SlotActionType.PICKUP,
                            client.player
                    );
                    state = State.DONE;
                }
                return;
            }

            if (screenWaitTicks >= SCREEN_TIMEOUT_TICKS) {
                state = State.CANCELLED;
            }
        }
    }

    private boolean playerHasSixRowContainer(MinecraftClient client) {
        if (!(client.player.currentScreenHandler instanceof GenericContainerScreenHandler handler)) {
            return false;
        }
        return handler.getRows() == 6 && handler.slots.size() > TARGET_SLOT;
    }
}
