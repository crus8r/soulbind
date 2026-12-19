package com.omnispell.mixin;

import com.omnispell.item.WandItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A wand's name is drawn by the spell bar, above it, so the usual item name does not run into it. */
@Mixin(Gui.class)
public abstract class WandNameMixin {
	@Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
	private void omnispell$wandName(GuiGraphics g, CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (player != null && WandItem.isWand(player.getMainHandItem())) ci.cancel();
	}
}
