package com.radaeli.hotbarlocker.neoforge;

import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLocker;
import com.radaeli.hotbarlocker.neoforge.network.HotbarLockerNeoForgeNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = HotbarLocker.MOD_ID)
public final class HotbarLockerNeoForgeEvents {
    private HotbarLockerNeoForgeEvents() { }

    @SubscribeEvent public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) { sync(event); }
    @SubscribeEvent public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) { sync(event); }
    @SubscribeEvent public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) { sync(event); }
    @SubscribeEvent public static void onClone(PlayerEvent.Clone event) {
        HotbarLockService.setMask(event.getEntity(), HotbarLockService.mask(event.getOriginal()));
    }

    private static void sync(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) HotbarLockerNeoForgeNetwork.sync(player);
    }
}
