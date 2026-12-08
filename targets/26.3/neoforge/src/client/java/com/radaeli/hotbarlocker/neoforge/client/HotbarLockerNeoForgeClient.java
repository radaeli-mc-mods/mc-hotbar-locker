package com.radaeli.hotbarlocker.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.hotbarlocker.HotbarLocker;
import com.radaeli.hotbarlocker.neoforge.network.ToggleLockPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

@EventBusSubscriber(modid = HotbarLocker.MOD_ID, value = Dist.CLIENT)
public final class HotbarLockerNeoForgeClient {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
            Identifier.fromNamespaceAndPath(HotbarLocker.MOD_ID, "general"));
    private static final KeyMapping TOGGLE = new KeyMapping("key.hotbarlocker.toggle",
            InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY);

    private HotbarLockerNeoForgeClient() { }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(TOGGLE);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            if (client.player != null) {
                ClientPacketDistributor.sendToServer(new ToggleLockPayload(client.player.getInventory().getSelectedSlot()));
            }
        }
    }
}
