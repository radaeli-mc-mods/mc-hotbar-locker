package com.radaeli.hotbarlocker.tests;

import com.mojang.authlib.GameProfile;
import com.radaeli.hotbarlocker.CreativeClearPlanner;
import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLockerApi;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket;
import net.minecraft.network.protocol.game.ServerboundPickItemFromEntityPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.jspecify.annotations.Nullable;

/** Shared integration scenarios exercising real Mixin hooks on GameTestServer. */
public final class HotbarLockerScenarios {
    private HotbarLockerScenarios() { }

    public static void runAll(GameTestHelper helper) {
        creativePickSkipsLockedSlot(helper);
        circularPickWrapsAndPrefersEmpty(helper);
        allLockedCreativePickUsesMainInventory(helper);
        fullMainInventoryNeverEvictsLockedStack(helper);
        creativeReplacementPreservesDisplacedStack(helper);
        occupiedReplacementWithNoMainSpaceAborts(helper);
        pickExistingLockedHotbarItemStillSelectsIt(helper);
        survivalPickSwapsOnlyUnlockedDestination(helper);
        survivalPickWithAllLockedIsNoOp(helper);
        nbtRoundTripAndMissingTagReset(helper);
        manualMovementAndConsumptionStayAllowed(helper);
        integrationApiFiltersLocksAndInvalidSlots(helper);
        serverToggleRejectsInvalidSlotsAndTogglesValidSlot(helper);
        creativeClearPreservesLockedHotbarAndClearsOthers(helper);
        creativeClearAllLockedPreservesHotbarAndClearsRest(helper);
        toggleSendsOverlayMessageAndPitchedSound(helper);
        pickPacketReportsRedirectedSelection(helper);
        creativePickWithBlockDataRespectsLocks(helper);
        entityPickPacketRespectsLocks(helper);
        invalidStoredMaskIsSanitized(helper);
        helper.succeed();
    }

    private static ServerPlayer newPlayer(GameTestHelper helper, GameType mode) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "hotbar-test");
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        player.connection = new ServerGamePacketListenerImpl(
                server, connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(mode);
        return player;
    }

    private static void creativePickSkipsLockedSlot(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
        HotbarLockService.setMask(p, 1);
        p.getInventory().addAndPickItem(new ItemStack(Items.STONE));
        check(helper, p.getInventory().getSelectedSlot() == 1, "Pick should select unlocked slot 1");
        check(helper, p.getInventory().getItem(0).getCount() == 7, "Locked stack changed");
        check(helper, p.getInventory().getItem(1).is(Items.STONE), "Picked stack missing");
    }

    private static void circularPickWrapsAndPrefersEmpty(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND));
        p.getInventory().setSelectedSlot(8);
        p.getInventory().setItem(1, ItemStack.EMPTY);
        HotbarLockService.setMask(p, 1 << 8);
        p.getInventory().addAndPickItem(new ItemStack(Items.STONE));
        check(helper, p.getInventory().getSelectedSlot() == 1, "Empty unlocked slot must beat occupied slot across wrap");
    }

    private static void allLockedCreativePickUsesMainInventory(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        HotbarLockService.setMask(p, 511);
        p.getInventory().addAndPickItem(new ItemStack(Items.STONE));
        for (int i = 0; i < 9; i++) check(helper, p.getInventory().getItem(i).isEmpty(), "Locked empty slot was written");
        check(helper, p.getInventory().getItem(9).is(Items.STONE), "Missing main-inventory fallback");
        check(helper, p.getInventory().getSelectedSlot() == 0, "Main-inventory fallback changed selection");
    }

    private static void fullMainInventoryNeverEvictsLockedStack(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
        HotbarLockService.setMask(p, 511);
        p.getInventory().addAndPickItem(new ItemStack(Items.STONE));
        for (int i = 0; i < 36; i++) {
            check(helper, p.getInventory().getItem(i).is(Items.DIAMOND) && p.getInventory().getItem(i).getCount() == i + 1,
                    "Full-inventory pick lost or duplicated stack " + i);
        }
    }

    private static void creativeReplacementPreservesDisplacedStack(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
        HotbarLockService.setMask(p, 1);
        p.getInventory().addAndPickItem(new ItemStack(Items.STONE));
        check(helper, p.getInventory().getSelectedSlot() == 1, "Replacement used wrong slot");
        check(helper, p.getInventory().getItem(9).is(Items.DIAMOND) && p.getInventory().getItem(9).getCount() == 2,
                "Displaced stack not preserved in main inventory");
    }

    private static void occupiedReplacementWithNoMainSpaceAborts(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND));
        p.getInventory().setItem(0, ItemStack.EMPTY);
        HotbarLockService.setMask(p, 1);
        p.getInventory().addAndPickItem(new ItemStack(Items.STONE));
        check(helper, p.getInventory().getItem(0).isEmpty(), "Locked empty slot used as eviction destination");
        for (int i = 1; i < 36; i++) {
            check(helper, p.getInventory().getItem(i).is(Items.DIAMOND), "Unsafe occupied replacement");
        }
    }

    private static void pickExistingLockedHotbarItemStillSelectsIt(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        helper.setBlock(BlockPos.ZERO, Blocks.STONE);
        BlockPos stonePos = helper.absolutePos(BlockPos.ZERO);
        p.setPos(stonePos.getX() + 0.5, stonePos.getY() + 1.0, stonePos.getZ() + 0.5);
        p.getInventory().setItem(8, new ItemStack(Items.STONE, 12));
        HotbarLockService.setMask(p, 511);
        p.connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(stonePos, false));
        check(helper, p.getInventory().getSelectedSlot() == 8 && p.getInventory().getItem(8).getCount() == 12,
                "Existing locked item not selectable");
    }

    private static void survivalPickSwapsOnlyUnlockedDestination(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.SURVIVAL);
        HotbarLockService.setMask(p, 1);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
        p.getInventory().setItem(12, new ItemStack(Items.STONE, 32));
        p.getInventory().pickSlot(12);
        check(helper, p.getInventory().getSelectedSlot() == 1 && p.getInventory().getItem(1).getCount() == 32,
                "Survival swap missed safe slot");
        check(helper, p.getInventory().getItem(12).isEmpty() && p.getInventory().getItem(0).is(Items.DIAMOND),
                "Swap corrupted source/lock");
    }

    private static void survivalPickWithAllLockedIsNoOp(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.SURVIVAL);
        HotbarLockService.setMask(p, 511);
        p.getInventory().setItem(12, new ItemStack(Items.STONE, 32));
        p.getInventory().pickSlot(12);
        check(helper, p.getInventory().getSelectedSlot() == 0 && p.getInventory().getItem(12).getCount() == 32,
                "Fully locked survival swap mutated inventory");
    }

    private static void nbtRoundTripAndMissingTagReset(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        HotbarLockService.setMask(p, 341);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        p.saveWithoutId(output);
        CompoundTag tag = output.buildResult();
        check(helper, tag.getIntOr(HotbarLockService.NBT_KEY, -1) == 341, "Mixin did not save mask");

        HotbarLockService.setMask(p, 0);
        p.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), tag));
        check(helper, HotbarLockService.mask(p) == 341, "Mixin did not restore mask");

        tag.remove(HotbarLockService.NBT_KEY);
        p.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), tag));
        check(helper, HotbarLockService.mask(p) == 0, "Missing player NBT leaked previous state");
    }

    private static void manualMovementAndConsumptionStayAllowed(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.SURVIVAL);
        HotbarLockService.setMask(p, 511);
        p.getInventory().setItem(0, new ItemStack(Items.STONE, 4));
        p.getInventory().getItem(0).shrink(1);
        check(helper, p.getInventory().getItem(0).getCount() == 3, "Normal consumption blocked");

        p.inventoryMenu.clicked(36, 0, ClickType.PICKUP, p);
        check(helper, p.getInventory().getItem(0).isEmpty() && p.inventoryMenu.getCarried().getCount() == 3,
                "Manual pickup blocked");
        p.inventoryMenu.clicked(37, 0, ClickType.PICKUP, p);
        check(helper, p.getInventory().getItem(1).getCount() == 3 && p.inventoryMenu.getCarried().isEmpty(),
                "Manual placement into locked slot blocked");

        p.getInventory().setSelectedSlot(8);
        check(helper, p.getInventory().getSelectedSlot() == 8, "Selection of locked slot blocked");

        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        p.getInventory().setItem(8, tool);
        tool.hurtAndBreak(1, helper.getLevel(), p, ignored -> { });
        check(helper, tool.getDamageValue() == 1, "Normal tool damage blocked");

        p.getFoodData().setFoodLevel(10);
        ItemStack food = new ItemStack(Items.APPLE, 2);
        p.getInventory().setItem(0, food);
        food.finishUsingItem(helper.getLevel(), p);
        check(helper, food.getCount() == 1 && p.getFoodData().getFoodLevel() > 10, "Normal food consumption blocked");
    }

    private static void integrationApiFiltersLocksAndInvalidSlots(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        HotbarLockService.setMask(p, 1 << 8);
        check(helper, HotbarLockerApi.findReplacementSlot(p, 8).orElse(-1) == 0, "API wrap failed");
        HotbarLockService.setMask(p, 511);
        check(helper, HotbarLockerApi.findReplacementSlot(p, 8).isEmpty(), "API offered locked destination");
        check(helper, HotbarLockerApi.findReplacementSlot(p, -1).isEmpty()
                && HotbarLockerApi.findReplacementSlot(p, 9).isEmpty(), "API accepted invalid slot");
    }

    private static void serverToggleRejectsInvalidSlotsAndTogglesValidSlot(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.SURVIVAL);
        HotbarLockService.setMask(p, 0);
        check(helper, !HotbarLockService.toggleAndNotify(p, -1), "Invalid negative slot accepted");
        check(helper, !HotbarLockService.toggleAndNotify(p, 9), "Invalid out-of-range slot accepted");
        check(helper, HotbarLockService.mask(p) == 0, "Invalid toggle modified mask");

        check(helper, HotbarLockService.toggleAndNotify(p, 2), "Valid slot toggle failed");
        check(helper, HotbarLockService.mask(p) == (1 << 2), "Valid toggle did not set bit");
        check(helper, HotbarLockService.toggleAndNotify(p, 2), "Valid slot untoggle failed");
        check(helper, HotbarLockService.mask(p) == 0, "Valid untoggle did not clear bit");
    }

    private static void creativeClearPreservesLockedHotbarAndClearsOthers(GameTestHelper helper) {
        int mask = (1 << 0) | (1 << 8);
        ServerPlayer client = newPlayer(helper, GameType.CREATIVE);
        ServerPlayer server = newPlayer(helper, GameType.CREATIVE);
        for (ServerPlayer player : List.of(client, server)) {
            HotbarLockService.setMask(player, mask);
            player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
            player.getInventory().setItem(1, new ItemStack(Items.STONE, 10));
            player.getInventory().setItem(8, new ItemStack(Items.EMERALD, 3));
            player.getInventory().setItem(9, new ItemStack(Items.DIRT, 12));
            player.getInventory().setItem(20, new ItemStack(Items.OAK_PLANKS, 8));
            player.inventoryMenu.getSlot(5).set(new ItemStack(Items.DIAMOND_HELMET));
            player.inventoryMenu.getSlot(45).set(new ItemStack(Items.SHIELD));
        }

        List<Integer> synced = new ArrayList<>();
        HotbarLockService.clearCreativeInventory(client, menuSlot -> {
            synced.add(menuSlot);
            server.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(menuSlot, ItemStack.EMPTY));
        });

        check(helper, !synced.contains(36) && !synced.contains(44), "Creative clear synced locked hotbar slot as empty");
        check(helper, synced.contains(5) && synced.contains(9) && synced.contains(37) && synced.contains(45),
                "Creative clear skipped non-locked inventory slots");

        for (ServerPlayer player : List.of(client, server)) {
            check(helper, player.getInventory().getItem(0).is(Items.DIAMOND) && player.getInventory().getItem(0).getCount() == 5,
                    "Locked hotbar slot 0 was cleared");
            check(helper, player.getInventory().getItem(8).is(Items.EMERALD) && player.getInventory().getItem(8).getCount() == 3,
                    "Locked hotbar slot 8 was cleared");
            check(helper, player.getInventory().getItem(1).isEmpty(), "Unlocked hotbar slot 1 was not cleared");
            check(helper, player.getInventory().getItem(9).isEmpty() && player.getInventory().getItem(20).isEmpty(),
                    "Main inventory slots were not cleared");
            check(helper, player.inventoryMenu.getSlot(5).getItem().isEmpty()
                    && player.inventoryMenu.getSlot(45).getItem().isEmpty(), "Armor or offhand slot was not cleared");
        }
    }

    private static void creativeClearAllLockedPreservesHotbarAndClearsRest(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        HotbarLockService.setMask(p, 511);
        for (int i = 0; i < 9; i++) {
            p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
        }
        p.getInventory().setItem(9, new ItemStack(Items.DIRT, 16));
        p.getInventory().setItem(20, new ItemStack(Items.OAK_PLANKS, 8));
        p.inventoryMenu.getSlot(5).set(new ItemStack(Items.IRON_HELMET));
        p.inventoryMenu.getSlot(45).set(new ItemStack(Items.SHIELD));

        HotbarLockService.clearCreativeInventory(
                p, menuSlot -> check(helper, CreativeClearPlanner.shouldClearMenuSlot(511, menuSlot),
                        "Synced locked menuSlot " + menuSlot));

        for (int i = 0; i < 9; i++) {
            check(helper, p.getInventory().getItem(i).is(Items.DIAMOND) && p.getInventory().getItem(i).getCount() == i + 1,
                    "All-locked clear altered hotbar slot " + i);
        }
        check(helper, p.getInventory().getItem(9).isEmpty() && p.getInventory().getItem(20).isEmpty(),
                "All-locked clear left main inventory items");
        check(helper, p.inventoryMenu.getSlot(5).getItem().isEmpty()
                && p.inventoryMenu.getSlot(45).getItem().isEmpty(), "All-locked clear left armor or offhand");
    }

    /** 1.21.11 has no Player#playNotifySound, so the service builds both feedback packets itself. */
    private static void toggleSendsOverlayMessageAndPitchedSound(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.SURVIVAL);
        HotbarLockService.setMask(p, 0);
        for (boolean locked : new boolean[] {true, false}) {
            List<Packet<?>> sent = capturePackets(helper, p, () -> HotbarLockService.toggleAndNotify(p, 4));
            String key = locked ? "message.hotbarlocker.locked" : "message.hotbarlocker.unlocked";
            check(helper, sent.stream().anyMatch(packet -> packet instanceof ClientboundSystemChatPacket chat && chat.overlay()
                    && chat.content().getContents() instanceof TranslatableContents text
                    && text.getKey().equals(key) && text.getArgs()[0].equals(5)), "Missing overlay message " + key);
            float pitch = locked ? 0.65F : 1.25F;
            check(helper, sent.stream().anyMatch(packet -> packet instanceof ClientboundSoundPacket sound
                    && sound.getSound().value() == SoundEvents.EXPERIENCE_ORB_PICKUP
                    && sound.getPitch() == pitch && sound.getVolume() == 0.35F), "Missing toggle sound at pitch " + pitch);
        }
        check(helper, capturePackets(helper, p, () -> HotbarLockService.toggleAndNotify(p, 9)).isEmpty(),
                "Rejected toggle still notified the player");
    }

    private static void pickPacketReportsRedirectedSelection(GameTestHelper helper) {
        ServerPlayer p = playerNextToStone(helper, GameType.CREATIVE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
        HotbarLockService.setMask(p, 0b11);
        BlockPos stone = helper.absolutePos(BlockPos.ZERO);
        List<Packet<?>> sent = capturePackets(helper, p, () ->
                p.connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(stone, false)));
        check(helper, sent.stream().anyMatch(packet -> packet instanceof ClientboundSetHeldSlotPacket held && held.slot() == 2),
                "Client was not told about the redirected slot");
        check(helper, p.getInventory().getItem(2).is(Items.STONE) && p.getInventory().getItem(0).getCount() == 7
                && p.getInventory().getItem(1).isEmpty(), "Pick packet ignored locked slots");
    }

    private static void creativePickWithBlockDataRespectsLocks(GameTestHelper helper) {
        ServerPlayer p = playerNextToStone(helper, GameType.CREATIVE);
        HotbarLockService.setMask(p, 511);
        p.connection.handlePickItemFromBlock(new ServerboundPickItemFromBlockPacket(helper.absolutePos(BlockPos.ZERO), true));
        for (int i = 0; i < 9; i++) check(helper, p.getInventory().getItem(i).isEmpty(), "Data pick wrote locked slot " + i);
        check(helper, p.getInventory().getItem(9).is(Items.STONE), "Data pick lost the main-inventory fallback");
    }

    private static void entityPickPacketRespectsLocks(GameTestHelper helper) {
        ServerPlayer p = playerNextToStone(helper, GameType.CREATIVE);
        var cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(1, 1, 1));
        HotbarLockService.setMask(p, 1);
        p.connection.handlePickItemFromEntity(new ServerboundPickItemFromEntityPacket(cow.getId(), false));
        check(helper, p.getInventory().getItem(0).isEmpty() && p.getInventory().getItem(1).is(Items.COW_SPAWN_EGG),
                "Entity pick ignored locked slot");
        cow.discard();
    }

    private static void invalidStoredMaskIsSanitized(GameTestHelper helper) {
        ServerPlayer p = newPlayer(helper, GameType.CREATIVE);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        p.saveWithoutId(output);
        CompoundTag tag = output.buildResult();
        tag.putInt(HotbarLockService.NBT_KEY, -1);
        p.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), tag));
        check(helper, HotbarLockService.mask(p) == 511, "Out-of-range bits survived loading");
        tag.putString(HotbarLockService.NBT_KEY, "corrupted");
        p.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), tag));
        check(helper, HotbarLockService.mask(p) == 0, "Mistyped mask was not treated as missing");
    }

    private static ServerPlayer playerNextToStone(GameTestHelper helper, GameType mode) {
        ServerPlayer p = newPlayer(helper, mode);
        helper.setBlock(BlockPos.ZERO, Blocks.STONE);
        BlockPos stone = helper.absolutePos(BlockPos.ZERO);
        p.setPos(stone.getX() + 0.5, stone.getY() + 1.0, stone.getZ() + 0.5);
        return p;
    }

    /** Runs {@code action} with a connection that records outgoing packets. */
    private static List<Packet<?>> capturePackets(GameTestHelper helper, ServerPlayer player, Runnable action) {
        List<Packet<?>> sent = new ArrayList<>();
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        ServerGamePacketListenerImpl original = player.connection;
        player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player,
                CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet, @Nullable ChannelFutureListener listener) { sent.add(packet); }
        };
        try {
            action.run();
        } finally {
            player.connection = original;
        }
        return sent;
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
