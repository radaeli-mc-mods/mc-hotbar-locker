package com.radaeli.hotbarlocker.mixin.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.radaeli.hotbarlocker.client.LockAnimation;
import com.radaeli.hotbarlocker.client.LockSlotRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws lock frames under the selection sprite and items, tints the selection, then draws padlocks. */
@Mixin(Hud.class)
abstract class HudMixin {
    @Inject(
            method = "extractItemHotbar",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
                    ordinal = 0,
                    shift = At.Shift.AFTER
            )
    )
    private void hotbarlocker$renderLockFrames(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo callback) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        LockSlotRenderer.renderBackground(graphics, player, graphics.guiWidth() / 2 - 90, graphics.guiHeight() - 21);
    }

    @Redirect(
            method = "extractItemHotbar",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
                    ordinal = 1
            )
    )
    private void hotbarlocker$tintAndTraceSelection(
            GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite,
            int x, int y, int width, int height) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }
        int tint = LockSlotRenderer.selectionTint(player);
        graphics.blitSprite(pipeline, sprite, x, y, width, height, tint);
        int goldTint = LockAnimation.tintArgb(1F);
        LockSlotRenderer.renderSelectionTrace(graphics, player, graphics.guiWidth() / 2 - 90, graphics.guiHeight() - 21,
                (tx, ty) -> graphics.blitSprite(pipeline, sprite, tx, ty, width, height, goldTint));
    }

    @Inject(
            method = "extractItemHotbar",
            at = @At("TAIL")
    )
    private void hotbarlocker$renderLockBadges(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo callback) {
        Player player = Minecraft.getInstance().player;
        if (player == null) return;
        LockSlotRenderer.renderBadges(graphics, player, graphics.guiWidth() / 2 - 90, graphics.guiHeight() - 21);
    }
}
