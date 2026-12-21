package com.omnispell.client.costume;

import com.omnispell.costume.Costumes;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TieredItem;

/**
 * A character's blade: whatever weapon or tool someone in costume holds is drawn as their character's blade. Only the
 * drawing in the hand changes; in the inventory, on the ground and in every other way it is still the item it is.
 */
public final class HeldBlade {
	private HeldBlade() {
	}

	private static final Map<Item, ItemStack[]> SHOWN = new HashMap<>();

	public static ItemStack shown(LivingEntity holder, ItemStack stack, ItemDisplayContext context) {
		if (stack.isEmpty() || !(holder instanceof Player player) || !inHand(context) || !weaponOrTool(stack)) return stack;
		Costumes.Character character = Costumes.characterOf(player);
		if (character == null || character.blade() == null || (Costumes.off(player) & Costumes.BLADE) != 0) return stack;
		Item blade = character.blade().get();
		if (blade == null) return stack;
		ItemStack[] pair = SHOWN.computeIfAbsent(blade, b -> {
			ItemStack plain = new ItemStack(b);
			ItemStack glinting = new ItemStack(b);
			glinting.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			return new ItemStack[]{plain, glinting};
		});
		return pair[stack.hasFoil() ? 1 : 0]; // an enchanted weapon's blade still shimmers
	}

	private static boolean inHand(ItemDisplayContext context) {
		return context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
				|| context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
	}

	/** Swords, axes, pickaxes, shovels, hoes and maces, vanilla's or another mod's. Not bows, shields, tridents or wands: those move in ways a blade can't. */
	public static boolean weaponOrTool(ItemStack stack) {
		return stack.getItem() instanceof TieredItem || stack.getItem() instanceof MaceItem || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)
				|| stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES);
	}
}
