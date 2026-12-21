package com.omnispell.costume;

import com.omnispell.item.OmniItems;
import java.util.Locale;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Costumes: an amulet renamed at an anvil to a character's name dresses its wearer as that character, for everyone
 * who sees them. Only the look changes. The names match whatever the case.
 */
public final class Costumes {
	private Costumes() {
	}

	/** The costume an amulet calls up by its name, or null. */
	public static String of(ItemStack stack) {
		if (stack == null || !stack.is(OmniItems.AMULET)) return null;
		Component name = stack.get(DataComponents.CUSTOM_NAME);
		if (name == null) return null;
		return byName(name.getString());
	}

	public static String byName(String name) {
		String n = name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
		return switch (n) {
			case "savior" -> "savior";
			case "dauntless", "savior hooded", "hooded savior" -> "savior_hooded";
			case "ava" -> "ava";
			default -> null;
		};
	}
}
