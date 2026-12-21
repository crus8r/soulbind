package com.omnispell.mixin;

import com.omnispell.client.ManaHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Messages over the hotbar rise clear of the spell bar while a wand is held. */
@Mixin(Gui.class)
public abstract class OverlayMessageMixin {
	@Inject(method = "renderOverlayMessage", at = @At("HEAD"))
	private void omnispell$rise(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		g.pose().pushPose();
		g.pose().translate(0, -ManaHud.overlayRise(Minecraft.getInstance(), g.guiHeight()), 0);
	}

	@Inject(method = "renderOverlayMessage", at = @At("RETURN"))
	private void omnispell$settle(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		g.pose().popPose();
	}
}
