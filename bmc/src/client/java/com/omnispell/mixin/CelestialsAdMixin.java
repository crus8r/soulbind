package com.omnispell.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Enhanced Celestials 6.0.2.6 opens a full-screen advert for its sequel every time you join a world, with no setting
 * to turn it off. This keeps it from being queued. Does nothing without the mod.
 */
@Pseudo
@Mixin(targets = "dev.corgitaco.enhancedcelestials.client.EC2AnnouncementTrigger", remap = false)
public abstract class CelestialsAdMixin {
	@Inject(method = "onLogin", at = @At("HEAD"), cancellable = true, require = 0)
	private static void omnispell$noAdvert(CallbackInfo ci) {
		ci.cancel();
	}
}
