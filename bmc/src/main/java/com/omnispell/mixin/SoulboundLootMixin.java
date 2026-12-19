package com.omnispell.mixin;

import com.omnispell.item.SoulboundRetired;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Random enchanting (loot chests, librarians' books) never rolls the retired Soulbound. */
@Mixin(EnchantRandomlyFunction.class)
public abstract class SoulboundLootMixin {
	@Inject(method = "run", at = @At("RETURN"), cancellable = true)
	private void omnispell$noSoulbound(ItemStack itemStack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
		cir.setReturnValue(SoulboundRetired.strip(cir.getReturnValue()));
	}
}
