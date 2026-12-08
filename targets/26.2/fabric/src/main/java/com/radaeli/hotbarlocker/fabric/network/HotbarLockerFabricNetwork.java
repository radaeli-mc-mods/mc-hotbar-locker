package com.radaeli.hotbarlocker.fabric.network;

import com.radaeli.hotbarlocker.HotbarLockService;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

public final class HotbarLockerFabricNetwork {
    private HotbarLockerFabricNetwork() { }

    public static void initializeServer() {
        PayloadTypeRegistry.serverboundPlay().register(ToggleLockPayload.TYPE, ToggleLockPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(LockStatePayload.TYPE, LockStatePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ToggleLockPayload.TYPE, (payload, context) -> context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (HotbarLockService.toggleAndNotify(player, payload.slot())) {
                sync(player);
            }
        }));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) ->
                HotbarLockService.setMask(newPlayer, HotbarLockService.mask(oldPlayer)));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> sync(newPlayer));
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> sync(player));
    }

    public static void sync(ServerPlayer player) {
        ServerPlayNetworking.send(player, new LockStatePayload(HotbarLockService.mask(player)));
    }
}
