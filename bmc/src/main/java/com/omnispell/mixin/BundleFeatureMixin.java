package com.omnispell.mixin;

import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bundles are still experimental in 1.21.1, but Soul Bind's starter kit comes in one: make them a normal item. */
@Mixin(Item.class)
public abstract class BundleFeatureMixin {
	@Inject(method = "requiredFeatures", at = @At("RETURN"), cancellable = true)
	private void omnispell$bundleAlways(CallbackInfoReturnable<FeatureFlagSet> cir) {
		if ((Object) this instanceof BundleItem) cir.setReturnValue(FeatureFlags.VANILLA_SET);
	}
}
