package com.radaeli.hotbarlocker.neoforge.tests;

import com.radaeli.hotbarlocker.neoforge.network.HotbarLockerNeoForgeNetwork;
import com.radaeli.hotbarlocker.neoforge.network.ToggleLockPayload;
import com.radaeli.hotbarlocker.tests.ClientValidation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

@EventBusSubscriber(modid = "hotbarlocker_tests", value = Dist.CLIENT)
public final class HotbarLockerClientSmoke {
    private static final ClientValidation VALIDATION = new ClientValidation(
            HotbarLockerNeoForgeNetwork::sync, slot -> ClientPacketDistributor.sendToServer(new ToggleLockPayload(slot)));

    private HotbarLockerClientSmoke() { }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) { VALIDATION.tick(); }
}
