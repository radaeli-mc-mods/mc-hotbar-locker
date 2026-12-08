package com.radaeli.hotbarlocker.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.hotbarlocker.HotbarLocker;
import com.radaeli.hotbarlocker.neoforge.network.ToggleLockPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = HotbarLocker.MOD_ID, value = Dist.CLIENT)
public final class HotbarLockerNeoForgeClient {
    private static final KeyMapping TOGGLE = new KeyMapping("key.hotbarlocker.toggle",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.hotbarlocker");

    private HotbarLockerNeoForgeClient() { }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            if (client.player != null) {
                PacketDistributor.sendToServer(new ToggleLockPayload(client.player.getInventory().selected));
            }
        }
    }

    @EventBusSubscriber(modid = HotbarLocker.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(TOGGLE); }
    }
}
