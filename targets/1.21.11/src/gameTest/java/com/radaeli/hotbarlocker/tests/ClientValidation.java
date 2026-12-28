package com.radaeli.hotbarlocker.tests;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.client.LockAnimation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Drives a real 1.21.11 client on any loader: key input, packets, HUD pixels, inventory
 * screens, sound dispatch and world reload. Loader test mods call {@link #tick()} every
 * client tick; it stays idle unless {@code -Dhotbarlocker.clientSmoke=true}.
 */
public final class ClientValidation {
    private static final Logger LOGGER = LoggerFactory.getLogger("hotbarlocker/validation");
    private static final int F9 = 298;
    // Flat worlds put the player's feet at y=-60.
    private static final BlockPos TARGET = new BlockPos(0, -60, 0);
    private static final String WORLD = "validation-" + System.currentTimeMillis();

    // Loaders may construct this before the client instance exists.
    private Minecraft mc;
    private final Queue<Step> steps = new ArrayDeque<>();
    private final List<String> passed = new ArrayList<>();
    private final List<Float> sounds = new CopyOnWriteArrayList<>();
    private final Consumer<ServerPlayer> sync;
    private final IntConsumer sendToggle;
    private boolean requestedWorld;
    private boolean prepared;
    private boolean finished;
    private Step current;
    private int ticks;
    private CompletableFuture<Void> serverWork;
    private CompletableFuture<String> hudFailure;
    private KeyMapping toggle;
    private Player previousPlayer;

    /**
     * @param sync the loader's production server-to-client state sync
     * @param sendToggle the loader's production client-to-server toggle
     */
    public ClientValidation(Consumer<ServerPlayer> sync, IntConsumer sendToggle) {
        this.sync = sync;
        this.sendToggle = sendToggle;
    }

    public void tick() {
        if (!Boolean.getBoolean("hotbarlocker.clientSmoke") || finished) return;
        mc = Minecraft.getInstance();
        try {
            if (!requestedWorld) {
                if (mc.getOverlay() != null) return;
                if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("AccessibilityOnboarding")) {
                    mc.setScreen(new TitleScreen());
                }
                if (!(mc.screen instanceof TitleScreen)) return;
                requestedWorld = true;
                createWorld();
                return;
            }
            if (!prepared) {
                if (mc.player == null || mc.getSingleplayerServer() == null || mc.screen != null) return;
                prepareSteps();
                prepared = true;
            }
            if (current == null) {
                current = steps.poll();
                if (current == null) {
                    finish(null);
                    return;
                }
                ticks = 0;
                current.start.run();
            }
            ticks++;
            if (ticks == 100) LOGGER.info("Waiting for {} (screen={}, mask={}, sounds={})", current.name, mc.screen, mask(), sounds);
            if (ticks >= 15 && current.done.getAsBoolean()) {
                passed.add(current.name);
                LOGGER.info("PASS: {}", current.name);
                current = null;
            } else if (ticks > 600) {
                throw new AssertionError("Timed out: " + current.name);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void createWorld() {
        mc.options.renderDistance().set(4);
        mc.options.simulationDistance().set(5);
        mc.options.guiScale().set(2);
        mc.options.pauseOnLostFocus = false;
        mc.resizeDisplay();
        mc.getSoundManager().addListener((sound, events, range) -> {
            if (sound.getIdentifier().toString().equals("minecraft:entity.experience_orb.pickup")) {
                sounds.add(sound.getPitch());
            }
        });
        mc.createWorldOpenFlows().createFreshLevel(WORLD,
                new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT),
                new WorldOptions(42L, false, false),
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
                        .getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private void prepareSteps() {
        step("Toggle key is registered unbound in its own translated category", () -> {
            toggle = Arrays.stream(mc.options.keyMappings)
                    .filter(key -> key.getName().equals("key.hotbarlocker.toggle")).findFirst().orElseThrow();
            check(toggle.isUnbound() && toggle.isDefault(), "Toggle key must start unbound");
            check(toggle.getCategory().id().toString().equals("hotbarlocker:general"), "Wrong key category");
            check(toggle.getCategory().label().getString().equals("Hotbar Locker"), "Untranslated key category");
            // Sorting the controls list requires both categories to be registered.
            toggle.compareTo(mc.options.keyJump);
        }, () -> true);
        server("Prepare Creative test inventory", p -> {
            check(p.level().getServer() instanceof IntegratedServer, "Expected isolated integrated server");
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(0.5, -60, 3.5);
            p.level().setBlockAndUpdate(TARGET, Blocks.GOLD_BLOCK.defaultBlockState());
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
            HotbarLockService.setMask(p, 0);
            flush(p);
        });
        hud("unlocked-hud.png", 0, 0);
        step("Configurable key locks slot and dispatches low-pitch sound/message", () -> {
            toggle.setKey(InputConstants.Type.KEYSYM.getOrCreate(F9));
            KeyMapping.resetMapping();
            sounds.clear();
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(F9));
        }, () -> mask() == 1 && hasSound(0.65F)
                && overlay().equals(Component.translatable("message.hotbarlocker.locked", 1).getString()));
        hud("locked-selected-hud.png", 1, 0);
        step("Key unlocks slot and dispatches high-pitch sound/message", () -> {
            sounds.clear();
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(F9));
        }, () -> mask() == 0 && hasSound(1.25F)
                && overlay().equals(Component.translatable("message.hotbarlocker.unlocked", 1).getString()));
        step("Relock through production packet", () -> sendToggle.accept(0), () -> mask() == 1);
        // The integrated server shares the static state map, so change it after the payload was built.
        server("Send state 85, then drop it locally", p -> {
            HotbarLockService.setMask(p, 85);
            sync.accept(p);
            HotbarLockService.setMask(p, 0);
        });
        step("Client applies the state carried by the sync packet", () -> { }, () -> mask() == 85);
        hud("mixed-hud.png", 85, 1);

        server("Prepare Creative pick", p -> {
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
            HotbarLockService.setMask(p, 1);
            flush(p);
        });
        step("Real Creative middle-click redirects to unlocked hotbar", this::pick,
                () -> selected() == 1 && item(1).is(Items.GOLD_BLOCK) && item(0).getCount() == 7);
        verify("Server receives Creative redirected pick", p -> p.getInventory().getItem(0).getCount() == 7
                && p.getInventory().getItem(1).is(Items.GOLD_BLOCK) && p.getInventory().getSelectedSlot() == 1);

        server("Prepare all-locked Creative fallback", p -> {
            p.getInventory().clearContent();
            HotbarLockService.setMask(p, 511);
            flush(p);
        });
        step("Real Creative pick falls back to main inventory", this::pick, () -> item(9).is(Items.GOLD_BLOCK));
        verify("Main-inventory Creative fallback leaves the hotbar alone", p -> {
            for (int i = 0; i < 9; i++) if (!p.getInventory().getItem(i).isEmpty()) return false;
            return p.getInventory().getItem(9).is(Items.GOLD_BLOCK);
        });
        hud("all-locked-hud.png", 511, 0);

        server("Prepare occupied Creative replacement", p -> {
            p.getInventory().clearContent();
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, new ItemStack(Items.DIAMOND, i + 1));
            HotbarLockService.setMask(p, 1);
            flush(p);
        });
        step("Creative pick preserves displaced stack", this::pick,
                () -> item(9).is(Items.DIAMOND) && item(9).getCount() == 2 && item(1).is(Items.GOLD_BLOCK));

        server("Prepare Survival swap", p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
            p.getInventory().setItem(12, new ItemStack(Items.GOLD_BLOCK, 32));
            HotbarLockService.setMask(p, 1);
            flush(p);
        });
        step("Real Survival middle-click swaps into unlocked slot", this::pick,
                () -> selected() == 1 && item(1).getCount() == 32);
        verify("Survival swap preserves locked stack and source",
                p -> p.getInventory().getItem(0).getCount() == 7 && p.getInventory().getItem(12).isEmpty());

        server("Prepare Creative clear-inventory test", p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 7));
            p.getInventory().setItem(1, new ItemStack(Items.STONE, 8));
            p.getInventory().setItem(12, new ItemStack(Items.GOLD_BLOCK, 32));
            HotbarLockService.setMask(p, 1);
            flush(p);
        });
        step("Creative Shift-trash preserves protected slot", this::shiftTrash,
                () -> item(0).getCount() == 7 && item(1).isEmpty() && item(12).isEmpty());
        verify("Creative clear is synchronized without clearing locked stack",
                p -> p.getInventory().getItem(0).getCount() == 7 && p.getInventory().getItem(1).isEmpty()
                        && p.getInventory().getItem(12).isEmpty());
        step("Close inventory", () -> mc.setScreen(null), () -> mc.screen == null);
        step("Pause menu opens in a loaded world", () -> mc.setScreen(new PauseScreen(true)),
                () -> mc.screen instanceof PauseScreen);
        step("Close pause menu", () -> mc.setScreen(null), () -> mc.screen == null);

        server("Change dimension", p -> {
            HotbarLockService.setMask(p, 341);
            p.teleportTo(p.level().getServer().getLevel(Level.NETHER), 0.5, 90, 0.5, Set.of(), 0F, 0F, false);
        });
        step("Dimension change keeps locks", () -> { },
                () -> mc.level != null && mc.level.dimension() == Level.NETHER && mc.screen == null && mask() == 341);
        server("Return to Overworld", p -> p.teleportTo(
                p.level().getServer().getLevel(Level.OVERWORLD), 0.5, -59, 4.5, Set.of(), 0F, 0F, false));
        step("Overworld keeps locks", () -> { },
                () -> mc.level != null && mc.level.dimension() == Level.OVERWORLD && mc.screen == null && mask() == 341);
        server("Kill test player", p -> p.kill(p.level()));
        step("Respawn retains locks", () -> mc.player.respawn(),
                () -> mc.player != null && mc.player.isAlive() && mask() == 341);
        verify("Respawn keeps the server mask", p -> HotbarLockService.mask(p) == 341);

        step("Save and leave the world", () -> {
            previousPlayer = mc.player;
            mc.level.disconnect(Component.empty());
            mc.disconnectWithSavingScreen();
            mc.setScreen(new TitleScreen());
        }, () -> mc.player == null && mc.getSingleplayerServer() == null);
        step("Reload restores locks from the saved player", () -> {
            // Without this the static state map alone would satisfy the check.
            HotbarLockService.setMask(previousPlayer, 0);
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
        }, () -> {
            skipBackupPrompt();
            return mc.player != null && mc.screen == null && mask() == 341;
        });
        hud("reloaded-hud.png", 341, 0);
    }

    /** Forge flags the test world as experimental, so vanilla offers a backup before loading it. */
    private void skipBackupPrompt() {
        if (!(mc.screen instanceof BackupConfirmScreen screen)) return;
        String label = Component.translatable("selectWorld.backupJoinSkipButton").getString();
        screen.children().stream()
                .filter(child -> child instanceof Button button && button.getMessage().getString().equals(label))
                .map(Button.class::cast).findFirst().orElseThrow()
                .onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
    }

    private void shiftTrash() {
        try {
            var screen = new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), false);
            mc.setScreen(screen);
            var select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
            select.setAccessible(true);
            select.invoke(screen, BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(CreativeModeTabs.INVENTORY));
            var destroy = CreativeModeInventoryScreen.class.getDeclaredField("destroyItemSlot");
            destroy.setAccessible(true);
            var click = CreativeModeInventoryScreen.class.getDeclaredMethod(
                    "slotClicked", Slot.class, int.class, int.class, ClickType.class);
            click.setAccessible(true);
            check(destroy.get(screen) != null, "Creative inventory tab has no trash slot");
            click.invoke(screen, destroy.get(screen), -999, 0, ClickType.QUICK_MOVE);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void pick() {
        try {
            mc.hitResult = new BlockHitResult(Vec3.atCenterOf(TARGET), Direction.UP, TARGET, false);
            var method = Minecraft.class.getDeclaredMethod("pickBlock");
            method.setAccessible(true);
            method.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private String overlay() {
        try {
            var field = Gui.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            Component component = (Component) field.get(mc.gui);
            return component == null ? "" : component.getString();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Saves a screenshot and compares lock frames, padlocks and the selection color with {@code mask}. */
    private void hud(String name, int mask, int selectedSlot) {
        step("Settle HUD for " + name, () -> {
            mc.setScreen(null);
            mc.getToastManager().clear();
            mc.player.getInventory().setSelectedSlot(selectedSlot);
        }, () -> ticks >= 30);
        step("HUD pixels match " + name, () -> {
            hudFailure = new CompletableFuture<>();
            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, ignored -> { });
            int scale = mc.getWindow().getGuiScale();
            int left = mc.getWindow().getGuiScaledWidth() / 2 - 90;
            int top = mc.getWindow().getGuiScaledHeight() - 21;
            Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try (image) {
                    for (int slot = 0; slot < 9; slot++) {
                        boolean locked = (mask & (1 << slot)) != 0;
                        int x = left + slot * 20;
                        // The selection sprite covers the frame, so check that sprite on the selected slot.
                        int edge = slot == selectedSlot
                                ? image.getPixel((x + 10) * scale, (top - 1) * scale)
                                : image.getPixel((x + 10) * scale, (top + 18) * scale);
                        if (isGold(edge) != locked) {
                            hudFailure.complete("Slot " + slot + " edge is #" + Integer.toHexString(edge) + ", locked=" + locked);
                            return;
                        }
                        int outline = image.getPixel((x + LockAnimation.BADGE_X) * scale, (top + LockAnimation.BADGE_Y + 3) * scale);
                        if (near(outline, LockAnimation.OUTLINE) != locked) {
                            hudFailure.complete("Slot " + slot + " badge is #" + Integer.toHexString(outline) + ", locked=" + locked);
                            return;
                        }
                    }
                    hudFailure.complete("");
                } catch (Throwable failure) {
                    hudFailure.completeExceptionally(failure);
                }
            });
        }, () -> {
            if (!hudFailure.isDone()) return false;
            check(hudFailure.join().isEmpty(), hudFailure.join());
            return true;
        });
    }

    private static boolean isGold(int argb) {
        int red = argb >> 16 & 255;
        return red > 120 && red - (argb & 255) > 60;
    }

    private static boolean near(int actual, int expected) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs((actual >> shift & 255) - (expected >> shift & 255)) > 8) return false;
        }
        return true;
    }

    private void flush(ServerPlayer player) {
        player.getInventory().setSelectedSlot(0);
        player.inventoryMenu.broadcastChanges();
        player.connection.send(new ClientboundSetHeldSlotPacket(0));
        sync.accept(player);
    }

    private void server(String name, Consumer<ServerPlayer> action) {
        step(name, () -> {
            serverWork = new CompletableFuture<>();
            var server = mc.getSingleplayerServer();
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayer(uuid));
                    serverWork.complete(null);
                } catch (Throwable failure) {
                    serverWork.completeExceptionally(failure);
                }
            });
        }, () -> {
            if (!serverWork.isDone()) return false;
            serverWork.join();
            return true;
        });
    }

    private void verify(String name, Predicate<ServerPlayer> assertion) {
        server(name, player -> check(assertion.test(player), name));
    }

    private int mask() { return mc.player == null ? -1 : HotbarLockService.mask(mc.player); }
    private int selected() { return mc.player.getInventory().getSelectedSlot(); }
    private ItemStack item(int slot) { return mc.player.getInventory().getItem(slot); }
    private boolean hasSound(float pitch) { return sounds.stream().anyMatch(value -> Math.abs(value - pitch) < 0.02F); }
    private void step(String name, Runnable start, BooleanSupplier done) { steps.add(new Step(name, start, done)); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }

    private void finish(Throwable failure) {
        finished = true;
        String text = (failure == null ? "PASS\n"
                : "FAIL: " + (current == null ? "startup" : current.name) + "\n" + failure + "\n") + String.join("\n", passed);
        if (failure != null) LOGGER.error(text, failure);
        try {
            Files.writeString(Path.of(mc.gameDirectory.toString(), "result.txt"), text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        mc.stop();
    }

    private record Step(String name, Runnable start, BooleanSupplier done) { }
}
