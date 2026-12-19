package com.omnispell.item;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

/**
 * There is one Soul Bind. Ender Zoology (in the pack) brings its own "Soulbound" enchantment; it no longer comes
 * into the world: the enchanting table never offers it, and random enchanting (loot chests, librarians' books)
 * never rolls it. Items that already have it keep it, and it still works on them.
 */
public final class SoulboundRetired {
	private SoulboundRetired() {
	}

	public static final ResourceKey<Enchantment> SOULBOUND = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath("enderzoology", "soulbound"));

	public static boolean retired(Holder<Enchantment> holder) {
		return holder != null && holder.is(SOULBOUND);
	}

	/** The enchanting table's offers, without it. */
	public static List<EnchantmentInstance> filter(List<EnchantmentInstance> offers) {
		if (offers == null || offers.stream().noneMatch(e -> retired(e.enchantment))) return offers;
		List<EnchantmentInstance> kept = new java.util.ArrayList<>(offers);
		kept.removeIf(e -> retired(e.enchantment));
		return kept;
	}

	/** A freshly enchanted item, without it; a book left with nothing on it becomes a plain book. */
	public static ItemStack strip(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return stack;
		boolean[] had = {false};
		EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.removeIf(h -> {
			boolean r = retired(h);
			if (r) had[0] = true;
			return r;
		}));
		if (had[0] && stack.is(Items.ENCHANTED_BOOK) && EnchantmentHelper.getEnchantmentsForCrafting(stack).isEmpty()) return new ItemStack(Items.BOOK, stack.getCount());
		return stack;
	}
}
