package com.radaeli.hotbarlocker.fabric.tests;

import com.radaeli.hotbarlocker.fabric.network.LockStatePayload;
import com.radaeli.hotbarlocker.fabric.network.ToggleLockPayload;
import com.radaeli.hotbarlocker.tests.HotbarLockerScenarios;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;

public final class HotbarLockerFabricGameTests {
    @GameTest
    public void scenarios(GameTestHelper helper) {
        HotbarLockerScenarios.runAll(helper);
    }

    @GameTest
    public void payloads(GameTestHelper helper) {
        payloadContract(helper);
        helper.succeed();
    }

    /** Network ids and wire format are a published contract shared with every other target. */
    private static void payloadContract(GameTestHelper helper) {
        check(helper, ToggleLockPayload.TYPE.id().toString().equals("hotbarlocker:toggle_lock")
                && LockStatePayload.TYPE.id().toString().equals("hotbarlocker:lock_state"), "Payload ids changed");
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(
                Unpooled.buffer(), helper.getLevel().registryAccess());
        ToggleLockPayload.CODEC.encode(buffer, new ToggleLockPayload(8));
        check(helper, buffer.readableBytes() == 1 && ToggleLockPayload.CODEC.decode(buffer).slot() == 8, "Toggle payload format changed");
        LockStatePayload.CODEC.encode(buffer, new LockStatePayload(511));
        check(helper, buffer.readableBytes() == 2 && LockStatePayload.CODEC.decode(buffer).mask() == 511, "State payload format changed");
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
