package com.radaeli.hotbarlocker;

/** Pure slot-filtering rules for Creative Mode Shift-click clear inventory. */
public final class CreativeClearPlanner {
    /** Index of hotbar slot 0 inside {@code InventoryMenu}. */
    public static final int HOTBAR_MENU_SLOT_START = 36;

    private CreativeClearPlanner() {}

    /**
     * Returns {@code true} when Creative's Shift-click Clear Inventory action should empty
     * {@code menuSlot}. Protected hotbar slots (36..44) stay intact when locked.
     */
    public static boolean shouldClearMenuSlot(int lockMask, int menuSlot) {
        int hotbarSlot = menuSlot - HOTBAR_MENU_SLOT_START;
        return hotbarSlot < 0
                || hotbarSlot >= HotbarLocker.HOTBAR_SIZE
                || (lockMask & (1 << hotbarSlot)) == 0;
    }
}
