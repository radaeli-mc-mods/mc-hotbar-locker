package com.radaeli.hotbarlocker.forge.tests;

import com.radaeli.hotbarlocker.forge.HotbarLockerForgeNetwork;
import com.radaeli.hotbarlocker.tests.ClientValidation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "hotbarlocker_tests", value = Dist.CLIENT)
public final class HotbarLockerClientSmoke {
    private static final ClientValidation VALIDATION =
            new ClientValidation(HotbarLockerForgeNetwork::sync, HotbarLockerForgeNetwork::toggle);

    private HotbarLockerClientSmoke() { }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) { VALIDATION.tick(); }
}
