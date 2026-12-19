package com.omnispell.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * 1.21.1 gives each key to one action only, picked in no fixed order, so a spell key that shares its key with
 * another action (C and X are also the creative hotbar keys) can silently do nothing. Newer Minecraft, which
 * Omnispell was made for, lets every action bound to the key fire; this does the same.
 */
@Mixin(KeyMapping.class)
public abstract class SharedKeyMixin {
	@Shadow @Final private static Map<String, KeyMapping> ALL;
	@Shadow private InputConstants.Key key;
	@Shadow private int clickCount;

	@Shadow
	public abstract void setDown(boolean down);

	@Inject(method = "click", at = @At("HEAD"), cancellable = true)
	private static void omnispell$clickAll(InputConstants.Key key, CallbackInfo ci) {
		for (KeyMapping mapping : ALL.values()) {
			SharedKeyMixin self = (SharedKeyMixin) (Object) mapping;
			if (self.key.equals(key)) self.clickCount++;
		}
		ci.cancel();
	}

	@Inject(method = "set", at = @At("HEAD"), cancellable = true)
	private static void omnispell$setAll(InputConstants.Key key, boolean down, CallbackInfo ci) {
		for (KeyMapping mapping : ALL.values()) {
			SharedKeyMixin self = (SharedKeyMixin) (Object) mapping;
			if (self.key.equals(key)) self.setDown(down);
		}
		ci.cancel();
	}
}
