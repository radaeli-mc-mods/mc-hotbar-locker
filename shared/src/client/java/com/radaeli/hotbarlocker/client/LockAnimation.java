package com.radaeli.hotbarlocker.client;

import com.radaeli.hotbarlocker.HotbarLocker;
import java.util.Arrays;

/**
 * Pure Java 17 animation timeline, geometry, and color math for locked hotbar slots.
 *
 * <p>Render adapters supply the current time and issue version-specific draw calls
 * using the colors, coordinates, and clip rectangles computed here.
 */
public final class LockAnimation {
    // Lock timeline in milliseconds; unlocking plays it backwards.
    public static final long DURATION = 520L;
    public static final float FRAME_END = 380F;
    public static final float BADGE_START = 360F;
    public static final long SELECTION_FADE = 120L;

    // One arm of the frame: half of the bottom edge, one side, half of the top.
    public static final int ARM_LENGTH = 9 + 17 + 8;

    // Vanilla selection sprite, drawn two pixels above/left of the slot origin.
    public static final int SELECTION_WIDTH = 24;
    public static final int SELECTION_HEIGHT = 23;
    // Covers the sprite's outline plus its three light rows/columns.
    public static final int SELECTION_BAND = 5;
    // Multiplies the greenish light-gray vanilla sprite (0xDAEDD5) into roughly
    // the frame's gold (0xDABE55) while keeping its shading.
    public static final float SELECTION_TINT_R = 1F;
    public static final float SELECTION_TINT_G = 0.80F;
    public static final float SELECTION_TINT_B = 0.40F;

    public static final int FRAME_GOLD = 0xF0D9A33D;
    public static final int CORNER_GOLD = 0xFFF0C45A;
    public static final int GLOW_GOLD = 0xFFFFE9A8;
    public static final int TINT_GOLD = 0x30D9A33D;

    public static final int OUTLINE = 0xFF3A2306;
    public static final int SHACKLE = 0xFFC3C8CF;
    public static final int BODY_LIGHT = 0xFFF6D27A;
    public static final int BODY = 0xFFE0A93A;
    public static final int BODY_SHADE = 0xFFB07A22;

    // 7x8 padlock; rows 0..2 are the shackle, which drops into place on lock.
    public static final String[] PADLOCK = {
            ".ooooo.",
            ".o###o.",
            ".o#o#o.",
            "ooooooo",
            "o+++++o",
            "o==o==o",
            "o-----o",
            "ooooooo"
    };
    public static final int SHACKLE_ROWS = 3;
    public static final int BADGE_X = -1;
    public static final int BADGE_Y = -3;

    private Object trackedPlayer;
    private int lastMask;
    private final long[] changedAt = new long[HotbarLocker.HOTBAR_SIZE];
    private float selectionGold;
    private boolean selectionTracing;
    private long lastSelectionUpdate;

    public void track(Object playerKey, int mask, long now) {
        if (playerKey != trackedPlayer) {
            // Logging in or respawning shows existing locks without replaying them.
            trackedPlayer = playerKey;
            lastMask = mask;
            Arrays.fill(changedAt, Long.MIN_VALUE);
            // Lets the selection color jump straight to its target.
            lastSelectionUpdate = 0L;
            selectionTracing = false;
            return;
        }
        int changed = mask ^ lastMask;
        if (changed == 0) return;
        for (int slot = 0; slot < HotbarLocker.HOTBAR_SIZE; slot++) {
            if ((changed & 1 << slot) == 0) continue;
            long elapsed = elapsed(slot, now);
            // Toggling mid-animation reverses from the current position.
            changedAt[slot] = now - (DURATION - elapsed);
        }
        lastMask = mask;
    }

    public boolean isLocked(int slot) {
        return (lastMask & 1 << slot) != 0;
    }

    public long elapsed(int slot, long now) {
        if (changedAt[slot] == Long.MIN_VALUE) return DURATION;
        return Math.min(DURATION, Math.max(0L, now - changedAt[slot]));
    }

    /** Position on the lock timeline; 0 is unlocked, DURATION is fully locked. */
    public float timelineTime(int slot, long now) {
        long elapsed = elapsed(slot, now);
        return isLocked(slot) ? elapsed : DURATION - elapsed;
    }

    public float beginSelection(Object playerKey, int mask, int selectedSlot, long now) {
        track(playerKey, mask, now);
        boolean locked = isLocked(selectedSlot);
        boolean tracing = locked && timelineTime(selectedSlot, now) < FRAME_END;
        if (tracing) {
            // The trace paints gold over a vanilla-colored sprite.
            selectionGold = 0F;
        } else if (selectionTracing && locked) {
            // The trace just covered the whole sprite; hand over without a flash.
            selectionGold = 1F;
        } else {
            float step = (now - lastSelectionUpdate) / (float) SELECTION_FADE;
            float target = locked ? 1F : 0F;
            selectionGold = target > selectionGold
                    ? Math.min(target, selectionGold + step)
                    : Math.max(target, selectionGold - step);
        }
        selectionTracing = tracing;
        lastSelectionUpdate = now;
        return selectionGold;
    }

    public boolean isSelectionTracing() {
        return selectionTracing;
    }

    /** Computes the 5 clip rectangles for the gold selection trace overlay. */
    public ClipRect[] selectionTraceRects(int selectedSlot, long now) {
        if (!selectionTracing) return new ClipRect[0];
        float progress = easeInOutCubic(clamp01(timelineTime(selectedSlot, now) / FRAME_END));
        int half = SELECTION_WIDTH / 2;
        float length = progress * (half + SELECTION_HEIGHT + half);
        int bottom = Math.round(Math.min(length, half));
        int side = Math.round(clamp(length - half, SELECTION_HEIGHT));
        int across = Math.round(clamp(length - half - SELECTION_HEIGHT, half));

        return new ClipRect[] {
                new ClipRect(half - bottom, SELECTION_HEIGHT - SELECTION_BAND, half + bottom, SELECTION_HEIGHT),
                new ClipRect(0, SELECTION_HEIGHT - side, SELECTION_BAND, SELECTION_HEIGHT),
                new ClipRect(SELECTION_WIDTH - SELECTION_BAND, SELECTION_HEIGHT - side, SELECTION_WIDTH, SELECTION_HEIGHT),
                new ClipRect(0, 0, across, SELECTION_BAND),
                new ClipRect(SELECTION_WIDTH - across, 0, SELECTION_WIDTH, SELECTION_BAND)
        };
    }

    public static float frameProgress(float time) {
        return easeInOutCubic(clamp01(time / FRAME_END));
    }

    public static int frameColor(float time, boolean locking) {
        if (locking && time > FRAME_END) {
            // Brief glow once the frame closes, settling back to the base gold.
            float glow = 1F - clamp01((time - FRAME_END) / (DURATION - FRAME_END));
            return lerpColor(FRAME_GOLD, GLOW_GOLD, glow * glow);
        }
        return FRAME_GOLD;
    }

    public static int armPixelX(int step) {
        if (step < 9) return 9 - step;
        if (step < 26) return 1;
        return 2 + (step - 26);
    }

    public static int armPixelY(int step) {
        if (step < 9) return 18;
        if (step < 26) return 17 - (step - 9);
        return 1;
    }

    public static float tintRed(float gold) {
        return 1F + (SELECTION_TINT_R - 1F) * gold;
    }

    public static float tintGreen(float gold) {
        return 1F + (SELECTION_TINT_G - 1F) * gold;
    }

    public static float tintBlue(float gold) {
        return 1F + (SELECTION_TINT_B - 1F) * gold;
    }

    public static int tintArgb(float gold) {
        int r = Math.round(clamp01(tintRed(gold)) * 255F);
        int g = Math.round(clamp01(tintGreen(gold)) * 255F);
        int b = Math.round(clamp01(tintBlue(gold)) * 255F);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static float badgeProgress(float time) {
        return (time - BADGE_START) / (DURATION - BADGE_START);
    }

    public static float badgeAlpha(float progress) {
        return easeOutCubic(progress);
    }

    public static float badgeScale(float progress) {
        return 0.6F + 0.4F * easeOutBack(progress);
    }

    public static float badgeShackleLift(float progress) {
        // The shackle starts raised and drops into the body at the end: the "click".
        return 2F * (1F - easeInQuad(clamp01((progress - 0.4F) / 0.6F)));
    }

    public static int padlockPixelColor(char symbol) {
        return switch (symbol) {
            case 'o' -> OUTLINE;
            case '#' -> SHACKLE;
            case '+' -> BODY_LIGHT;
            case '=' -> BODY;
            case '-' -> BODY_SHADE;
            default -> 0;
        };
    }

    public static int scaleAlpha(int color, float factor) {
        int alpha = Math.round((color >>> 24) * clamp01(factor));
        return alpha << 24 | color & 0xFFFFFF;
    }

    public static int lerpColor(int from, int to, float t) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = from >>> shift & 0xFF;
            int b = to >>> shift & 0xFF;
            result |= Math.round(a + (b - a) * t) << shift;
        }
        return result;
    }

    public static float clamp(float value, float max) {
        return Math.max(0F, Math.min(max, value));
    }

    public static float clamp01(float value) {
        return Math.max(0F, Math.min(1F, value));
    }

    public static float easeInOutCubic(float t) {
        return t < 0.5F ? 4F * t * t * t : 1F - (float) Math.pow(-2F * t + 2F, 3) / 2F;
    }

    public static float easeOutCubic(float t) {
        float inverse = 1F - t;
        return 1F - inverse * inverse * inverse;
    }

    public static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1F;
        float shifted = t - 1F;
        return 1F + c3 * shifted * shifted * shifted + c1 * shifted * shifted;
    }

    public static float easeInQuad(float t) {
        return t * t;
    }

    public record ClipRect(int fromX, int fromY, int toX, int toY) {
        public boolean isEmpty() {
            return toX <= fromX || toY <= fromY;
        }
    }
}
