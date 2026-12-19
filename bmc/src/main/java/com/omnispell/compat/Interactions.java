package com.omnispell.compat;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;

/**
 * Newer Minecraft answers every use with one InteractionResult; 1.21.1 wraps an item's in a holder and a block's
 * item use in its own type. These turn the one into the other. SUCCESS_NO_ITEM_USED stands for newer Minecraft's
 * "try with an empty hand" (go on to the block's own use).
 */
public final class Interactions {
	private Interactions() {}

	public static InteractionResultHolder<ItemStack> held(InteractionResult result, ItemStack stack) {
		return new InteractionResultHolder<>(result, stack);
	}

	public static ItemInteractionResult onBlock(InteractionResult result) {
		return switch (result) {
			case SUCCESS -> ItemInteractionResult.SUCCESS;
			case CONSUME -> ItemInteractionResult.CONSUME;
			case CONSUME_PARTIAL -> ItemInteractionResult.CONSUME_PARTIAL;
			case FAIL -> ItemInteractionResult.FAIL;
			case SUCCESS_NO_ITEM_USED -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
			case PASS -> ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
		};
	}
}
