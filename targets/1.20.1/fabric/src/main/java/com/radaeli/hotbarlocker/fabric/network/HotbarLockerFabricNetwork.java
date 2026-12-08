package com.radaeli.hotbarlocker.fabric.network;

import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLocker;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;

public final class HotbarLockerFabricNetwork {
    public static final ResourceLocation TOGGLE_LOCK_ID = new ResourceLocation(HotbarLocker.MOD_ID, "toggle_lock");
    public static final ResourceLocation LOCK_STATE_ID = new ResourceLocation(HotbarLocker.MOD_ID, "lock_state");

    private HotbarLockerFabricNetwork() { }

    public static void initializeServer() {
        ServerPlayNetworking.registerGlobalReceiver(TOGGLE_LOCK_ID, (server, player, handler, buf, responseSender) -> {
            int slot = buf.readVarInt();
            server.execute(() -> {
                if (slot < 0 || slot >= HotbarLocker.HOTBAR_SIZE) return;
                boolean locked = HotbarLockService.state(player).toggle(slot);
                player.displayClientMessage(Component.translatable(
                        locked ? "message.hotbarlocker.locked" : "message.hotbarlocker.unlocked", slot + 1), true);
                player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.35f,
                        locked ? 0.65f : 1.25f);
                sync(player);
            });
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) ->
                HotbarLockService.setMask(newPlayer, HotbarLockService.mask(oldPlayer)));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> sync(newPlayer));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> sync(player));
    }

    public static void sync(ServerPlayer player) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(HotbarLockService.mask(player));
        ServerPlayNetworking.send(player, LOCK_STATE_ID, buf);
    }
}
