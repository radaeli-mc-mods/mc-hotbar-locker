package com.radaeli.hotbarlocker.fabric.tests;

import com.radaeli.hotbarlocker.fabric.network.HotbarLockerFabricNetwork;
import com.radaeli.hotbarlocker.fabric.network.ToggleLockPayload;
import com.radaeli.hotbarlocker.tests.ClientValidation;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class HotbarLockerClientSmoke implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientValidation validation = new ClientValidation(
                HotbarLockerFabricNetwork::sync, slot -> ClientPlayNetworking.send(new ToggleLockPayload(slot)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> validation.tick());
    }
}
