package com.omnispell.mixin;

import com.omnispell.item.SoulboundRetired;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The enchanting table (and every level-based enchanting) never offers the retired Soulbound. */
@Mixin(EnchantmentHelper.class)
public abstract class SoulboundTableMixin {
	@Inject(method = "getAvailableEnchantmentResults", at = @At("RETURN"), cancellable = true)
	private static void omnispell$noSoulbound(int value, ItemStack itemStack, Stream<Holder<Enchantment>> source, CallbackInfoReturnable<List<EnchantmentInstance>> cir) {
		cir.setReturnValue(SoulboundRetired.filter(cir.getReturnValue()));
	}
}
