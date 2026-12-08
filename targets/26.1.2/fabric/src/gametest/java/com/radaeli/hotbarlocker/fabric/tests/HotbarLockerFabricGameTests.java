package com.radaeli.hotbarlocker.fabric.tests;

import com.radaeli.hotbarlocker.tests.HotbarLockerScenarios;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class HotbarLockerFabricGameTests {
    @GameTest
    public void scenarios(GameTestHelper helper) {
        HotbarLockerScenarios.runAll(helper);
    }
}
