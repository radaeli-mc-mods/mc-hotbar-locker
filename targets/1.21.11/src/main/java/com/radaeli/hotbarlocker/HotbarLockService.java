package com.radaeli.hotbarlocker;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** State access and the vanilla-compatible hotbar destination policy. */
public final class HotbarLockService {
    public static final String NBT_KEY = "HotbarLockerLocks";
    private static final Map<UUID, HotbarLockState> STATES = new ConcurrentHashMap<>();

    private HotbarLockService() { }

    public static HotbarLockState state(Player player) {
        return STATES.computeIfAbsent(player.getUUID(), ignored -> new HotbarLockState());
    }

    public static void setMask(Player player, int mask) { state(player).setMask(mask); }
    public static int mask(Player player) { return state(player).mask(); }
    public static boolean allLocked(Player player) { return mask(player) == (1 << HotbarLocker.HOTBAR_SIZE) - 1; }

    /** Toggles a slot server-side, sends overlay feedback, and plays the lock/unlock sound. */
    public static boolean toggleAndNotify(ServerPlayer player, int slot) {
        if (slot < 0 || slot >= HotbarLocker.HOTBAR_SIZE) return false;
        boolean locked = state(player).toggle(slot);
        player.displayClientMessage(Component.translatable(
                locked ? "message.hotbarlocker.locked" : "message.hotbarlocker.unlocked", slot + 1), true);
        if (player.connection != null) {
            player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EXPERIENCE_ORB_PICKUP),
                    SoundSource.PLAYERS,
                    player.getX(), player.getY(), player.getZ(),
                    0.35f, locked ? 0.65f : 1.25f,
                    player.level().getRandom().nextLong()));
        }
        return true;
    }

    /** Returns an empty main-inventory slot only; the hotbar is intentionally excluded. */
    public static int firstEmptyMainInventorySlot(Inventory inventory) {
        int size = inventory.getNonEquipmentItems().size();
        for (int slot = HotbarLocker.HOTBAR_SIZE; slot < size; slot++) {
            if (inventory.getItem(slot).isEmpty()) return slot;
        }
        return -1;
    }

    /** Handles creative pick when every hotbar slot is protected. */
    public static boolean placePickedItemInMainInventory(Inventory inventory, ItemStack stack) {
        int destination = firstEmptyMainInventorySlot(inventory);
        if (destination < 0) return false;
        inventory.setItem(destination, stack.copy());
        return true;
    }

    /**
     * Mirrors vanilla's empty-first / replaceable-second selection but omits
     * protected slots. It deliberately does not affect manual selection.
     */
    public static int suitableHotbarSlot(Inventory inventory, int vanillaFallback) {
        HotbarLockState state = state(inventory.player);
        int selected = inventory.getSelectedSlot();
        for (int offset = 0; offset < HotbarLocker.HOTBAR_SIZE; offset++) {
            int slot = (selected + offset) % HotbarLocker.HOTBAR_SIZE;
            if (!state.isLocked(slot) && inventory.getItem(slot).isEmpty()) return slot;
        }
        for (int offset = 0; offset < HotbarLocker.HOTBAR_SIZE; offset++) {
            int slot = (selected + offset) % HotbarLocker.HOTBAR_SIZE;
            if (!state.isLocked(slot)) return slot;
        }
        return vanillaFallback;
    }

    /**
     * Clears every inventory menu slot not backed by a locked hotbar slot,
     * updating the local menu and forwarding each clear via {@code syncSlot}.
     */
    public static void clearCreativeInventory(Player player, IntConsumer syncSlot) {
        int lockMask = mask(player);
        var items = player.inventoryMenu.getItems();
        for (int menuSlot = 0; menuSlot < items.size(); menuSlot++) {
            if (!CreativeClearPlanner.shouldClearMenuSlot(lockMask, menuSlot)) continue;

            var slot = player.inventoryMenu.getSlot(menuSlot);
            if (slot.hasItem()) {
                slot.set(ItemStack.EMPTY);
            }
            syncSlot.accept(menuSlot);
        }
    }
}
