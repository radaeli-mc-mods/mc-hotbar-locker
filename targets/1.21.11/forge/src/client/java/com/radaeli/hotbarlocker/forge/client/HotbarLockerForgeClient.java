package com.radaeli.hotbarlocker.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLocker;
import com.radaeli.hotbarlocker.forge.HotbarLockerForgeNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = HotbarLocker.MOD_ID, value = Dist.CLIENT)
public final class HotbarLockerForgeClient {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(HotbarLocker.MOD_ID, "general"));
    private static final KeyMapping TOGGLE = new KeyMapping("key.hotbarlocker.toggle",
            InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);

    private HotbarLockerForgeClient() { }

    public static void applyMask(int mask) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            HotbarLockService.setMask(client.player, mask);
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            if (client.player != null) {
                HotbarLockerForgeNetwork.toggle(client.player.getInventory().getSelectedSlot());
            }
        }
    }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(TOGGLE); }
}
