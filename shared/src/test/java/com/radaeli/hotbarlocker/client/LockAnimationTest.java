package com.radaeli.hotbarlocker.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LockAnimationTest {
    @Test
    void switchingPlayerSnapsExistingLocksWithoutReplayingAnimation() {
        LockAnimation animation = new LockAnimation();
        Object playerA = new Object();
        animation.track(playerA, 1 << 2, 1000L);

        assertTrue(animation.isLocked(2));
        assertEquals((float) LockAnimation.DURATION, animation.timelineTime(2, 1000L));
        assertEquals(0F, animation.timelineTime(0, 1000L));
    }

    @Test
    void lockingAndMidAnimationUnlockReverseContinuously() {
        LockAnimation animation = new LockAnimation();
        Object player = new Object();
        animation.track(player, 0, 1000L);
        animation.track(player, 1, 1000L);

        assertEquals(0F, animation.timelineTime(0, 1000L));
        assertEquals(260F, animation.timelineTime(0, 1260L));
        assertFalse(animation.timelineTime(0, 1260L) > LockAnimation.BADGE_START);
        assertTrue(animation.timelineTime(0, 1400L) > LockAnimation.BADGE_START);
        assertEquals((float) LockAnimation.DURATION, animation.timelineTime(0, 1600L));

        // Unlock halfway through (at 260ms into a 520ms lock).
        animation.track(player, 0, 1260L);
        assertEquals(260F, animation.timelineTime(0, 1260L));
        assertEquals(0F, animation.timelineTime(0, 1520L));
    }

    @Test
    void selectionTraceHandsOffToFullGoldWithoutFlashing() {
        LockAnimation animation = new LockAnimation();
        Object player = new Object();
        animation.track(player, 0, 1000L);
        animation.track(player, 1, 1000L);

        float duringTrace = animation.beginSelection(player, 1, 0, 1100L);
        assertEquals(0F, duringTrace);
        assertTrue(animation.isSelectionTracing());
        assertEquals(5, animation.selectionTraceRects(0, 1100L).length);

        float afterTrace = animation.beginSelection(player, 1, 0, 1400L);
        assertEquals(1F, afterTrace);
        assertFalse(animation.isSelectionTracing());
    }

    @Test
    void colorAndArmGeometryStayConsistentWithOriginalConstants() {
        assertEquals(0x00D9A33D, LockAnimation.scaleAlpha(LockAnimation.FRAME_GOLD, 0F));
        assertEquals(LockAnimation.FRAME_GOLD, LockAnimation.scaleAlpha(LockAnimation.FRAME_GOLD, 1F));
        assertEquals(0xFFFFCC66, LockAnimation.tintArgb(1F));
        assertEquals(9, LockAnimation.armPixelX(0));
        assertEquals(18, LockAnimation.armPixelY(0));
        assertEquals(1, LockAnimation.armPixelX(9));
        assertEquals(17, LockAnimation.armPixelY(9));
        assertEquals(9, LockAnimation.armPixelX(34 - 1));
        assertEquals(1, LockAnimation.armPixelY(34 - 1));
    }
}
