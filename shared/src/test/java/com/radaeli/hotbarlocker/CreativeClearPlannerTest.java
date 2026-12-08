package com.radaeli.hotbarlocker;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreativeClearPlannerTest {
    @Test
    void clearsAllMenuSlotsWhenUnlocked() {
        for (int menuSlot = 0; menuSlot <= 45; menuSlot++) {
            assertTrue(CreativeClearPlanner.shouldClearMenuSlot(0, menuSlot),
                    "Expected menuSlot " + menuSlot + " to clear when mask is 0");
        }
    }

    @Test
    void preservesSingleLockedHotbarSlotsAtBoundaries() {
        int slot0Mask = 1;
        assertFalse(CreativeClearPlanner.shouldClearMenuSlot(slot0Mask, 36));
        assertTrue(CreativeClearPlanner.shouldClearMenuSlot(slot0Mask, 37));
        assertTrue(CreativeClearPlanner.shouldClearMenuSlot(slot0Mask, 35));
        assertTrue(CreativeClearPlanner.shouldClearMenuSlot(slot0Mask, 45));

        int slot8Mask = 1 << 8;
        assertFalse(CreativeClearPlanner.shouldClearMenuSlot(slot8Mask, 44));
        assertTrue(CreativeClearPlanner.shouldClearMenuSlot(slot8Mask, 43));
        assertTrue(CreativeClearPlanner.shouldClearMenuSlot(slot8Mask, 45));
    }

    @Test
    void preservesOnlyLockedSlotsInPartialMask() {
        int lockMask = (1 << 1) | (1 << 4) | (1 << 7);
        for (int menuSlot = 0; menuSlot <= 45; menuSlot++) {
            boolean expectedClear = menuSlot != 37 && menuSlot != 40 && menuSlot != 43;
            if (expectedClear) {
                assertTrue(CreativeClearPlanner.shouldClearMenuSlot(lockMask, menuSlot),
                        "Expected non-locked menuSlot " + menuSlot + " to clear");
            } else {
                assertFalse(CreativeClearPlanner.shouldClearMenuSlot(lockMask, menuSlot),
                        "Expected locked menuSlot " + menuSlot + " to stay intact");
            }
        }
    }

    @Test
    void allLockedHotbarPreservesHotbarAndClearsArmorMainAndOffhand() {
        int allLocked = 511;
        for (int menuSlot = 0; menuSlot <= 45; menuSlot++) {
            boolean inHotbar = menuSlot >= 36 && menuSlot <= 44;
            if (inHotbar) {
                assertFalse(CreativeClearPlanner.shouldClearMenuSlot(allLocked, menuSlot),
                        "Expected locked hotbar menuSlot " + menuSlot + " to be preserved");
            } else {
                assertTrue(CreativeClearPlanner.shouldClearMenuSlot(allLocked, menuSlot),
                        "Expected non-hotbar menuSlot " + menuSlot + " to clear even when all hotbar slots are locked");
            }
        }
    }
}
