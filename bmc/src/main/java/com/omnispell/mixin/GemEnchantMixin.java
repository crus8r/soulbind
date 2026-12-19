package com.omnispell.mixin;

import com.omnispell.charm.Charms;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gems take enchanting (only charms ever land on them), as the newer version does with its enchantable component. */
@Mixin(Item.class)
public abstract class GemEnchantMixin {
	@Inject(method = "isEnchantable", at = @At("HEAD"), cancellable = true)
	private void omnispell$gemEnchantable(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if (Charms.enchantability((Item) (Object) this) > 0) cir.setReturnValue(true);
	}

	@Inject(method = "getEnchantmentValue", at = @At("HEAD"), cancellable = true)
	private void omnispell$gemEnchantability(CallbackInfoReturnable<Integer> cir) {
		int value = Charms.enchantability((Item) (Object) this);
		if (value > 0) cir.setReturnValue(value);
	}
}
