package com.radaeli.hotbarlocker.client;

import com.radaeli.hotbarlocker.HotbarLockService;
import com.radaeli.hotbarlocker.HotbarLocker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

/**
 * Draws locked hotbar slots for 26.1.2+ using animation timelines and geometry
 * from {@link LockAnimation}.
 */
public final class LockSlotRenderer {
    private static final LockAnimation ANIMATION = new LockAnimation();

    private LockSlotRenderer() {}

    /** Frame and tint; call after the hotbar background and before the selection and items. */
    public static void renderBackground(GuiGraphicsExtractor graphics, Player player, int left, int top) {
        long now = Util.getMillis();
        ANIMATION.track(player, HotbarLockService.state(player).mask(), now);
        for (int slot = 0; slot < HotbarLocker.HOTBAR_SIZE; slot++) {
            float time = ANIMATION.timelineTime(slot, now);
            if (time <= 0F) continue;
            drawFrame(graphics, left + slot * 20, top, time, ANIMATION.isLocked(slot));
        }
    }

    /** Padlock badges; call after the items so the badge sits on top. */
    public static void renderBadges(GuiGraphicsExtractor graphics, Player player, int left, int top) {
        long now = Util.getMillis();
        ANIMATION.track(player, HotbarLockService.state(player).mask(), now);
        boolean startedStratum = false;
        for (int slot = 0; slot < HotbarLocker.HOTBAR_SIZE; slot++) {
            float time = ANIMATION.timelineTime(slot, now);
            if (time <= LockAnimation.BADGE_START) continue;
            if (!startedStratum) {
                graphics.nextStratum();
                startedStratum = true;
            }
            drawBadge(graphics, left + slot * 20, top, LockAnimation.badgeProgress(time));
        }
    }

    private static void drawFrame(GuiGraphicsExtractor graphics, int x, int y, float time, boolean locking) {
        float progress = LockAnimation.frameProgress(time);
        graphics.fill(x + 2, y + 2, x + 18, y + 18, LockAnimation.scaleAlpha(LockAnimation.TINT_GOLD, progress));

        int color = LockAnimation.frameColor(time, locking);
        if (progress >= 1F) {
            graphics.fill(x + 1, y + 1, x + 19, y + 2, color);
            graphics.fill(x + 1, y + 18, x + 19, y + 19, color);
            graphics.fill(x + 1, y + 2, x + 2, y + 18, color);
            graphics.fill(x + 18, y + 2, x + 19, y + 18, color);
            int corner = color == LockAnimation.FRAME_GOLD ? LockAnimation.CORNER_GOLD : color;
            graphics.fill(x + 1, y + 1, x + 2, y + 2, corner);
            graphics.fill(x + 18, y + 1, x + 19, y + 2, corner);
            graphics.fill(x + 1, y + 18, x + 2, y + 19, corner);
            graphics.fill(x + 18, y + 18, x + 19, y + 19, corner);
            return;
        }

        float length = progress * LockAnimation.ARM_LENGTH;
        for (int step = 0; step < LockAnimation.ARM_LENGTH; step++) {
            float coverage = LockAnimation.clamp01(length - step);
            if (coverage <= 0F) break;
            int px = LockAnimation.armPixelX(step);
            int py = LockAnimation.armPixelY(step);
            int pixel = LockAnimation.scaleAlpha(color, coverage);
            graphics.fill(x + px, y + py, x + px + 1, y + py + 1, pixel);
            graphics.fill(x + 19 - px, y + py, x + 20 - px, y + py + 1, pixel);
        }
    }

    /** Computes the ARGB tint for vanilla's hotbar selection sprite. */
    public static int selectionTint(Player player) {
        long now = Util.getMillis();
        float gold = ANIMATION.beginSelection(player, HotbarLockService.state(player).mask(),
                player.getInventory().getSelectedSlot(), now);
        return LockAnimation.tintArgb(gold);
    }

    /**
     * While the selected slot is locking, redraws the selection sprite in gold
     * clipped to the part of the frame path traced so far.
     */
    public static void renderSelectionTrace(GuiGraphicsExtractor graphics, Player player, int left, int top,
                                            SelectionSprite sprite) {
        if (!ANIMATION.isSelectionTracing()) return;
        int slot = player.getInventory().getSelectedSlot();
        int x = left + slot * 20 - 2;
        int y = top - 2;
        LockAnimation.ClipRect[] rects = ANIMATION.selectionTraceRects(slot, Util.getMillis());
        for (LockAnimation.ClipRect rect : rects) {
            if (rect.isEmpty()) continue;
            graphics.enableScissor(x + rect.fromX(), y + rect.fromY(), x + rect.toX(), y + rect.toY());
            sprite.draw(x, y);
            graphics.disableScissor();
        }
    }

    /** Draws the version-specific vanilla selection sprite tinted gold at a GUI position. */
    @FunctionalInterface
    public interface SelectionSprite {
        void draw(int x, int y);
    }

    private static void drawBadge(GuiGraphicsExtractor graphics, int x, int y, float progress) {
        float alpha = LockAnimation.badgeAlpha(progress);
        float scale = LockAnimation.badgeScale(progress);
        float shackleLift = LockAnimation.badgeShackleLift(progress);

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x + LockAnimation.BADGE_X + 3.5F, y + LockAnimation.BADGE_Y + 4F);
        pose.scale(scale, scale);
        pose.translate(-3.5F, -4F);
        for (int row = 0; row < LockAnimation.PADLOCK.length; row++) {
            if (row == LockAnimation.SHACKLE_ROWS) {
                pose.translate(0F, shackleLift);
            } else if (row == 0) {
                pose.translate(0F, -shackleLift);
            }
            String line = LockAnimation.PADLOCK[row];
            for (int column = 0; column < line.length(); column++) {
                int color = LockAnimation.padlockPixelColor(line.charAt(column));
                if (color != 0) graphics.fill(column, row, column + 1, row + 1, LockAnimation.scaleAlpha(color, alpha));
            }
        }
        pose.popMatrix();
    }
}
