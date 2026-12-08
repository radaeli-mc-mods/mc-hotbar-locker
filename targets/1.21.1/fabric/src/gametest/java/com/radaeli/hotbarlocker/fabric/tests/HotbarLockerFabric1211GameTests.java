package com.radaeli.hotbarlocker.fabric.tests;

import com.radaeli.hotbarlocker.CreativeClearPlanner;
import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLockerApi;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

public final class HotbarLockerFabric1211GameTests implements FabricGameTest {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void creativePickSkipsLockedSlot(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
        HotbarLockService.setMask(p, 1);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        check(h, p.getInventory().selected == 1, "Pick should select unlocked slot 1");
        check(h, p.getInventory().getItem(0).getCount() == 7, "Locked stack changed");
        check(h, p.getInventory().getItem(1).is(Items.STONE), "Picked stack missing");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void circularPickWrapsAndPrefersEmpty(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND));
        p.getInventory().selected = 8;
        p.getInventory().setItem(1, ItemStack.EMPTY);
        HotbarLockService.setMask(p, 1 << 8);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        check(h, p.getInventory().selected == 1, "Empty unlocked slot must beat occupied slot across wrap");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void allLockedCreativePickUsesMainInventory(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        HotbarLockService.setMask(p, 511);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        for (int i = 0; i < 9; i++) check(h, p.getInventory().getItem(i).isEmpty(), "Locked empty slot was written");
        check(h, p.getInventory().getItem(9).is(Items.STONE), "Missing main-inventory fallback");
        check(h, p.getInventory().selected == 0, "Main-inventory fallback changed selection");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void fullMainInventoryNeverEvictsLockedStack(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
        HotbarLockService.setMask(p, 511);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        for (int i = 0; i < 36; i++) {
            check(h, p.getInventory().getItem(i).is(Items.DIAMOND) && p.getInventory().getItem(i).getCount() == i + 1,
                    "Full-inventory pick lost or duplicated stack " + i);
        }
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void creativeReplacementPreservesDisplacedStack(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
        HotbarLockService.setMask(p, 1);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        check(h, p.getInventory().selected == 1, "Replacement used wrong slot");
        check(h, p.getInventory().getItem(9).is(Items.DIAMOND) && p.getInventory().getItem(9).getCount() == 2,
                "Displaced stack not preserved in main inventory");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void occupiedReplacementWithNoMainSpaceAborts(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND));
        p.getInventory().setItem(0, ItemStack.EMPTY);
        HotbarLockService.setMask(p, 1);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        check(h, p.getInventory().getItem(0).isEmpty(), "Locked empty slot used as eviction destination");
        for (int i = 1; i < 36; i++) check(h, p.getInventory().getItem(i).is(Items.DIAMOND), "Unsafe occupied replacement");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void pickExistingLockedHotbarItemStillSelectsIt(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        p.getInventory().setItem(8, new ItemStack(Items.STONE, 12));
        HotbarLockService.setMask(p, 511);
        p.getInventory().setPickedItem(new ItemStack(Items.STONE));
        check(h, p.getInventory().selected == 8 && p.getInventory().getItem(8).getCount() == 12,
                "Existing locked item not selectable");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void survivalPickSwapsOnlyUnlockedDestination(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        HotbarLockService.setMask(p, 1);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        p.getInventory().setItem(12, new ItemStack(Items.STONE, 32));
        p.getInventory().pickSlot(12);
        check(h, p.getInventory().selected == 1 && p.getInventory().getItem(1).getCount() == 32,
                "Survival swap missed safe slot");
        check(h, p.getInventory().getItem(12).isEmpty() && p.getInventory().getItem(0).is(Items.DIAMOND),
                "Swap corrupted source/lock");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void survivalPickWithAllLockedIsNoOp(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        HotbarLockService.setMask(p, 511);
        p.getInventory().setItem(12, new ItemStack(Items.STONE, 32));
        p.getInventory().pickSlot(12);
        check(h, p.getInventory().selected == 0 && p.getInventory().getItem(12).getCount() == 32,
                "Fully locked survival swap mutated inventory");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void nbtRoundTripAndMissingTagReset(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        HotbarLockService.setMask(p, 341);
        CompoundTag tag = new CompoundTag();
        p.addAdditionalSaveData(tag);
        check(h, tag.getInt(HotbarLockService.NBT_KEY) == 341, "Mixin did not save mask");
        HotbarLockService.setMask(p, 0);
        p.readAdditionalSaveData(tag);
        check(h, HotbarLockService.mask(p) == 341, "Mixin did not restore mask");
        tag.remove(HotbarLockService.NBT_KEY);
        p.readAdditionalSaveData(tag);
        check(h, HotbarLockService.mask(p) == 0, "Missing player NBT leaked previous state");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void manualMovementAndConsumptionStayAllowed(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        HotbarLockService.setMask(p, 511);
        p.getInventory().setItem(0, new ItemStack(Items.STONE, 4));
        p.getInventory().getItem(0).shrink(1);
        check(h, p.getInventory().getItem(0).getCount() == 3, "Normal consumption blocked");
        p.inventoryMenu.clicked(36, 0, ClickType.PICKUP, p);
        check(h, p.getInventory().getItem(0).isEmpty() && p.inventoryMenu.getCarried().getCount() == 3,
                "Manual pickup blocked");
        p.inventoryMenu.clicked(37, 0, ClickType.PICKUP, p);
        check(h, p.getInventory().getItem(1).getCount() == 3 && p.inventoryMenu.getCarried().isEmpty(),
                "Manual placement into locked slot blocked");
        p.getInventory().swapPaint(1);
        check(h, p.getInventory().selected == 8, "Scroll selection of locked slot blocked");
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        p.getInventory().setItem(8, tool);
        tool.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
        check(h, tool.getDamageValue() == 1, "Normal tool damage blocked");
        p.getFoodData().setFoodLevel(10);
        ItemStack food = new ItemStack(Items.APPLE, 2);
        p.getInventory().setItem(0, food);
        food.finishUsingItem(h.getLevel(), p);
        check(h, food.getCount() == 1 && p.getFoodData().getFoodLevel() > 10, "Normal food consumption blocked");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void integrationApiFiltersLocksAndInvalidSlots(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        HotbarLockService.setMask(p, 1 << 8);
        check(h, HotbarLockerApi.findReplacementSlot(p, 8).orElse(-1) == 0, "API wrap failed");
        HotbarLockService.setMask(p, 511);
        check(h, HotbarLockerApi.findReplacementSlot(p, 8).isEmpty(), "API offered locked destination");
        check(h, HotbarLockerApi.findReplacementSlot(p, -1).isEmpty() && HotbarLockerApi.findReplacementSlot(p, 9).isEmpty(),
                "API accepted invalid slot");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void creativeClearPreservesLockedHotbarAndClearsOthers(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        HotbarLockService.setMask(p, (1 << 0) | (1 << 8));
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        p.getInventory().setItem(1, new ItemStack(Items.STONE, 10));
        p.getInventory().setItem(8, new ItemStack(Items.EMERALD, 3));
        p.getInventory().setItem(9, new ItemStack(Items.DIRT, 12));
        p.getInventory().setItem(20, new ItemStack(Items.OAK_PLANKS, 8));
        p.inventoryMenu.getSlot(5).set(new ItemStack(Items.DIAMOND_HELMET));
        p.inventoryMenu.getSlot(45).set(new ItemStack(Items.SHIELD));

        List<Integer> synced = new ArrayList<>();
        HotbarLockService.clearCreativeInventory(p, synced::add);

        check(h, !synced.contains(36) && !synced.contains(44), "Creative clear synced locked hotbar slot");
        check(h, synced.contains(5) && synced.contains(9) && synced.contains(37) && synced.contains(45),
                "Creative clear skipped non-locked inventory slots");
        check(h, p.getInventory().getItem(0).is(Items.DIAMOND) && p.getInventory().getItem(0).getCount() == 5,
                "Locked hotbar slot 0 was cleared");
        check(h, p.getInventory().getItem(8).is(Items.EMERALD) && p.getInventory().getItem(8).getCount() == 3,
                "Locked hotbar slot 8 was cleared");
        check(h, p.getInventory().getItem(1).isEmpty(), "Unlocked hotbar slot 1 was not cleared");
        check(h, p.getInventory().getItem(9).isEmpty() && p.getInventory().getItem(20).isEmpty(),
                "Main inventory slots were not cleared");
        check(h, p.inventoryMenu.getSlot(5).getItem().isEmpty() && p.inventoryMenu.getSlot(45).getItem().isEmpty(),
                "Armor or offhand slot was not cleared");
        h.succeed();
    }

    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void creativeClearAllLockedPreservesHotbarAndClearsRest(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        HotbarLockService.setMask(p, 511);
        for (int i = 0; i < 9; i++) {
            p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
        }
        p.getInventory().setItem(9, new ItemStack(Items.DIRT, 16));
        p.inventoryMenu.getSlot(5).set(new ItemStack(Items.IRON_HELMET));
        p.inventoryMenu.getSlot(45).set(new ItemStack(Items.SHIELD));

        HotbarLockService.clearCreativeInventory(
                p, menuSlot -> check(h, CreativeClearPlanner.shouldClearMenuSlot(511, menuSlot),
                        "Synced locked menuSlot " + menuSlot));

        for (int i = 0; i < 9; i++) {
            check(h, p.getInventory().getItem(i).is(Items.DIAMOND) && p.getInventory().getItem(i).getCount() == i + 1,
                    "All-locked clear altered hotbar slot " + i);
        }
        check(h, p.getInventory().getItem(9).isEmpty()
                && p.inventoryMenu.getSlot(5).getItem().isEmpty()
                && p.inventoryMenu.getSlot(45).getItem().isEmpty(),
                "All-locked clear failed to empty unlocked slots");
        h.succeed();
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }
}
