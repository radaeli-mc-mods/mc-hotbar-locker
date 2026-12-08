package com.radaeli.hotbarlocker.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLocker;
import com.radaeli.hotbarlocker.fabric.network.LockStatePayload;
import com.radaeli.hotbarlocker.fabric.network.ToggleLockPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HotbarLockerFabricClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(HotbarLocker.MOD_ID + "/client");
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(HotbarLocker.MOD_ID, "general"));
    private static final KeyMapping TOGGLE_LOCK = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.hotbarlocker.toggle", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(LockStatePayload.TYPE, (payload, context) -> context.client().execute(() -> {
            if (context.client().player == null) return;
            HotbarLockService.setMask(context.client().player, payload.mask());
        }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (TOGGLE_LOCK.consumeClick()) {
                if (client.player == null) continue;
                ClientPlayNetworking.send(new ToggleLockPayload(client.player.getInventory().getSelectedSlot()));
            }
        });
        LOGGER.info("{} client adapter initialized on Fabric", HotbarLocker.MOD_ID);
    }
}
