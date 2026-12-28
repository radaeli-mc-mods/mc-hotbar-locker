package com.radaeli.hotbarlocker.forge;

import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLocker;
import com.radaeli.hotbarlocker.forge.client.HotbarLockerForgeClient;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

public final class HotbarLockerForgeNetwork {
    private static final SimpleChannel CHANNEL = ChannelBuilder.named(Identifier.fromNamespaceAndPath(HotbarLocker.MOD_ID, "main"))
            .networkProtocolVersion(1).simpleChannel();

    private HotbarLockerForgeNetwork() { }

    public static void initialize() {
        CHANNEL.messageBuilder(Toggle.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((packet, buffer) -> buffer.writeVarInt(packet.slot()))
                .decoder(buffer -> new Toggle(buffer.readVarInt()))
                .consumerMainThread(HotbarLockerForgeNetwork::handleToggle).add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> buffer.writeVarInt(packet.mask()))
                .decoder(buffer -> new State(buffer.readVarInt()))
                .consumerMainThread(HotbarLockerForgeNetwork::handleState).add();
    }

    public static void toggle(int slot) { CHANNEL.send(new Toggle(slot), PacketDistributor.SERVER.noArg()); }
    public static void sync(ServerPlayer player) { CHANNEL.send(new State(HotbarLockService.mask(player)), PacketDistributor.PLAYER.with(player)); }

    private static void handleToggle(Toggle packet, CustomPayloadEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player != null && HotbarLockService.toggleAndNotify(player, packet.slot())) sync(player);
        context.setPacketHandled(true);
    }

    private static void handleState(State packet, CustomPayloadEvent.Context context) {
        if (FMLEnvironment.dist == Dist.CLIENT) HotbarLockerForgeClient.applyMask(packet.mask());
        context.setPacketHandled(true);
    }

    private record Toggle(int slot) { }
    private record State(int mask) { }
}
