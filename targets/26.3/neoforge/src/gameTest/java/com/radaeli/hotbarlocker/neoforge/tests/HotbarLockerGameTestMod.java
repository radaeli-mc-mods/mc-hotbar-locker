package com.radaeli.hotbarlocker.neoforge.tests;

import com.radaeli.hotbarlocker.tests.HotbarLockerScenarios;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod("hotbarlocker_tests")
public final class HotbarLockerGameTestMod {
    private static final String MOD_ID = "hotbarlocker_tests";
    private static final Identifier SCENARIOS_ID = Identifier.fromNamespaceAndPath(MOD_ID, "scenarios");
    private static final ResourceKey<Consumer<GameTestHelper>> SCENARIOS_FN =
            ResourceKey.create(Registries.TEST_FUNCTION, SCENARIOS_ID);

    public HotbarLockerGameTestMod(IEventBus modBus) {
        DeferredRegister<Consumer<GameTestHelper>> functions = DeferredRegister.create(Registries.TEST_FUNCTION, MOD_ID);
        functions.register("scenarios", () -> (Consumer<GameTestHelper>) HotbarLockerScenarios::runAll);
        functions.register(modBus);
        modBus.addListener(HotbarLockerGameTestMod::registerTests);
    }

    private static void registerTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(MOD_ID, "default"));
        event.registerTest(SCENARIOS_ID, new FunctionGameTestInstance(
                SCENARIOS_FN,
                new TestData<>(environment, Identifier.fromNamespaceAndPath(MOD_ID, "empty"), 100, 0, true)));
    }
}
