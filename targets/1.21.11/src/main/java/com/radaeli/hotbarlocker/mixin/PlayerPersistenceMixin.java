package com.radaeli.hotbarlocker.mixin;

import com.radaeli.hotbarlocker.HotbarLockService;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerPersistenceMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void hotbarlocker$saveLocks(ValueOutput output, CallbackInfo callback) {
        output.putInt(HotbarLockService.NBT_KEY, HotbarLockService.mask((Player) (Object) this));
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void hotbarlocker$loadLocks(ValueInput input, CallbackInfo callback) {
        HotbarLockService.setMask((Player) (Object) this, input.getIntOr(HotbarLockService.NBT_KEY, 0));
    }
}
