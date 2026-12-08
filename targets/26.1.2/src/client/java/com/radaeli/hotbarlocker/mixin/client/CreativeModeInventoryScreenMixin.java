package com.radaeli.hotbarlocker.mixin.client;

import com.radaeli.hotbarlocker.HotbarLockService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps protected hotbar stacks when Creative's Shift-click trash action clears inventory. */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeModeInventoryScreenMixin {
    @Shadow private Slot destroyItemSlot;

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void hotbarlocker$clearCreativeInventoryExceptLockedHotbar(
            Slot slot, int slotId, int button, ContainerInput input, CallbackInfo callback) {
        if (slot == null || slot != destroyItemSlot || input != ContainerInput.QUICK_MOVE) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gameMode == null) return;
        if (HotbarLockService.mask(minecraft.player) == 0) return;

        HotbarLockService.clearCreativeInventory(
                minecraft.player,
                menuSlot -> minecraft.gameMode.handleCreativeModeItemAdd(ItemStack.EMPTY, menuSlot));
        callback.cancel();
    }
}
