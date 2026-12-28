package com.radaeli.hotbarlocker.forge.tests;

import com.radaeli.hotbarlocker.tests.HotbarLockerScenarios;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;

/** Never included in the distributable JAR. The test instance is declared in {@code data/}. */
@Mod("hotbarlocker_tests")
public final class HotbarLockerGameTestMod {
    public HotbarLockerGameTestMod(FMLJavaModLoadingContext context) {
        DeferredRegister<Consumer<GameTestHelper>> functions =
                DeferredRegister.create(Registries.TEST_FUNCTION, "hotbarlocker_tests");
        functions.register("scenarios", () -> HotbarLockerScenarios::runAll);
        functions.register(context.getModBusGroup());
    }
}
