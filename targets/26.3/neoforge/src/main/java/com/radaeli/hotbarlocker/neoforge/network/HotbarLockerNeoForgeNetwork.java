package com.radaeli.hotbarlocker.neoforge.network;

import com.radaeli.hotbarlocker.HotbarLockService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class HotbarLockerNeoForgeNetwork {
    private HotbarLockerNeoForgeNetwork() { }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToServer(ToggleLockPayload.TYPE, ToggleLockPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    if (HotbarLockService.toggleAndNotify(player, payload.slot())) {
                        sync(player);
                    }
                }))
                .playToClient(LockStatePayload.TYPE, LockStatePayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
                    HotbarLockService.setMask(context.player(), payload.mask());
                }));
    }

    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new LockStatePayload(HotbarLockService.mask(player)));
    }
}
