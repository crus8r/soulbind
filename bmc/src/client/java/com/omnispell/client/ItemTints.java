package com.omnispell.client;

import com.omnispell.compat.Tints;
import com.omnispell.item.OmniItems;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * Colours for the items whose layers are tinted: the wand's wood and core, a waypoint's gem, an amulet's gem,
 * a brew's liquid, a familiar's orb and an egg's shell and trim, and dyed attire.
 * The colours come from the tint component (index 0, 1 as the newer version's model data).
 */
public final class ItemTints {
	private ItemTints() {
	}

	private static int opaque(int rgb) {
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	/** Layer i takes the tint at index map[i]; -1 leaves the layer as it is. */
	private static void tints(net.minecraft.world.level.ItemLike item, int[] map, int[] defaults) {
		ColorProviderRegistry.ITEM.register((ItemStack stack, int layer) -> {
			if (layer < 0 || layer >= map.length || map[layer] < 0) return -1;
			return opaque(Tints.get(stack, map[layer], defaults[layer]));
		}, item);
	}

	private static void dyed(net.minecraft.world.level.ItemLike item, int undyed) {
		ColorProviderRegistry.ITEM.register((ItemStack stack, int layer) -> layer == 0 ? opaque(DyedItemColor.getOrDefault(stack, undyed)) : -1, item);
	}

	public static void register() {
		tints(OmniItems.WAND, new int[]{0, 1}, new int[]{12096607, 5658198});
		tints(OmniItems.WAYPOINT_ITEM, new int[]{-1, 0}, new int[]{-1, 11579576});
		tints(OmniItems.AMULET, new int[]{-1, 0}, new int[]{-1, 0x9650D2}); // the gem takes its core's colour
		tints(OmniItems.BREW, new int[]{-1, 0}, new int[]{-1, 11562994});
		tints(OmniItems.FAMILIAR, new int[]{0, -1}, new int[]{13213951, -1});
		tints(OmniItems.FAMILIAR_EGG, new int[]{0, 1}, new int[]{15525594, 10130570});
		dyed(OmniItems.WIZARD_HAT, -10580108);
		dyed(OmniItems.WIZARD_BOOTS, -10580108);
		dyed(OmniItems.WIZARD_ROBE, -6305385);
	}
}
