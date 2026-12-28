package com.radaeli.hotbarlocker.neoforge.tests;

import com.radaeli.hotbarlocker.neoforge.network.LockStatePayload;
import com.radaeli.hotbarlocker.neoforge.network.ToggleLockPayload;
import com.radaeli.hotbarlocker.tests.HotbarLockerScenarios;
import io.netty.buffer.Unpooled;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("hotbarlocker_tests")
public final class HotbarLockerGameTestMod {
    private static final String MOD_ID = "hotbarlocker_tests";

    public HotbarLockerGameTestMod(IEventBus modBus) {
        DeferredRegister<Consumer<GameTestHelper>> functions = DeferredRegister.create(Registries.TEST_FUNCTION, MOD_ID);
        functions.register("scenarios", () -> (Consumer<GameTestHelper>) HotbarLockerScenarios::runAll);
        functions.register("payloads", () -> helper -> {
            payloadContract(helper);
            helper.succeed();
        });
        functions.register(modBus);
        modBus.addListener(HotbarLockerGameTestMod::registerTests);
    }

    private static void registerTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(MOD_ID, "default"));
        for (String name : new String[] {"scenarios", "payloads"}) {
            Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, name);
            event.registerTest(id, new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, id),
                    new TestData<>(environment, Identifier.fromNamespaceAndPath(MOD_ID, "empty"), 100, 0, true)));
        }
    }

    /** Network ids and wire format are a published contract shared with every other target. */
    private static void payloadContract(GameTestHelper helper) {
        check(helper, ToggleLockPayload.TYPE.id().toString().equals("hotbarlocker:toggle_lock")
                && LockStatePayload.TYPE.id().toString().equals("hotbarlocker:lock_state"), "Payload ids changed");
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(
                Unpooled.buffer(), helper.getLevel().registryAccess(), ConnectionType.NEOFORGE);
        ToggleLockPayload.CODEC.encode(buffer, new ToggleLockPayload(8));
        check(helper, buffer.readableBytes() == 1 && ToggleLockPayload.CODEC.decode(buffer).slot() == 8, "Toggle payload format changed");
        LockStatePayload.CODEC.encode(buffer, new LockStatePayload(511));
        check(helper, buffer.readableBytes() == 2 && LockStatePayload.CODEC.decode(buffer).mask() == 511, "State payload format changed");
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
