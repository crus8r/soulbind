package com.omnispell.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.omnispell.client.ClientSettings;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * BadOptimizations keeps the light levels until something it watches changes, and it does not watch Dark sight. This
 * asks for fresh ones when the setting changes. It lands after that mod's own mixin, and does nothing without the mod.
 */
@Mixin(value = LightTexture.class, priority = 1500)
public abstract class DarkSightNowMixin {
	@Unique private float omnispell$lastSight = -1;

	@SuppressWarnings({"UnresolvedMixinReference", "MixinAnnotationTarget"})
	@ModifyReturnValue(method = "bo$isDirty", at = @At("RETURN"), require = 0, remap = false)
	private boolean omnispell$sightChanged(boolean dirty) {
		float sight = ClientSettings.get().darkSight;
		if (sight == omnispell$lastSight) return dirty;
		omnispell$lastSight = sight;
		return true;
	}
}
