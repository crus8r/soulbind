package com.omnispell.item;

import com.omnispell.block.WandBenchBlock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/**
 * What is too rare to lose lying on the ground: a wand with a boss-tier core (or one set in its sockets), and the
 * rarest cores themselves. Dropped, they never despawn, and fire, lava, cactus and blasts cannot take them (in lava
 * they bob to the top, as anything does). Nothing says so; it simply holds.
 */
public final class Keepsakes {
	private Keepsakes() {
	}

	/** Loose cores kept safe: the boss-tier ones (the totem drops from every evoker, and netherite needs no help with fire). */
	private static final java.util.Set<String> LOOSE = java.util.Set.of("beacon", "warden_heart", "nether_star", "dragon_egg", "dragon_head", "conduit",
			"heavy_core", "enchanted_golden_apple", "heart_of_the_sea", "wither_skeleton_skull");

	public static boolean precious(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		if (WandItem.isWand(stack)) {
			if (WandBenchBlock.PRECIOUS.contains(WandItem.core(stack))) return true;
			for (String socket : WandItem.sockets(stack)) if (WandBenchBlock.PRECIOUS.contains(socket)) return true;
			return false;
		}
		String worn = Amulets.coreId(stack);
		if (worn != null) return WandBenchBlock.PRECIOUS.contains(worn); // an amulet set with one of them
		String core = WandParts.coreIdOf(stack);
		return core != null && LOOSE.contains(core);
	}

	/** An item entity entering the world (dropped, or loaded with its chunk). */
	public static void onEntityLoad(Entity entity) {
		if (!(entity instanceof ItemEntity item) || !precious(item.getItem())) return;
		item.setUnlimitedLifetime();
		item.setInvulnerable(true);
	}
}
