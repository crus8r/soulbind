package com.soulbind.mixin;

import com.soulbind.SoulBind;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla anvils assume enchanted books never stack. Soul Bind books do, so:
 *  - a stack on the right would be eaten whole for one use, and
 *  - a stack on the left would be upgraded whole for the price of one.
 * This makes the anvil use exactly one book from each side.
 * Anvil slots: 0 = left input, 1 = right input, 2 = result.
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin {

	@Unique
	private boolean soulbind$trimmedResult = false;
	@Unique
	private ItemStack soulbind$leftoverLeft = ItemStack.EMPTY;
	@Unique
	private ItemStack soulbind$leftoverRight = ItemStack.EMPTY;

	@Unique
	private int soulbind$stack = 0;

	/** One book of a stack is worked on: a whole stack would be "too expensive" whatever it cost. */
	@Inject(method = "createResult", at = @At("HEAD"), require = 0)
	private void soulbind$oneBookIn(CallbackInfo ci) {
		ItemStack left = ((AbstractContainerMenu) (Object) this).getSlot(0).getItem();
		soulbind$stack = 0;
		if (left.getCount() > 1 && SoulBind.isSoulBindBook(left)) {
			soulbind$stack = left.getCount();
			left.setCount(1);
		}
	}

	@Inject(method = "createResult", at = @At("RETURN"), require = 0)
	private void soulbind$oneBookOut(CallbackInfo ci) {
		AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
		ItemStack left = self.getSlot(0).getItem();
		ItemStack result = self.getSlot(2).getItem();
		if (soulbind$stack > 1) left.setCount(soulbind$stack);
		soulbind$stack = 0;
		soulbind$trimmedResult = false;
		SoulBind.capGearLevel(result);
		if (left.getCount() > 1 && SoulBind.isSoulBindBook(left) && !result.isEmpty()) {
			result.setCount(1);
			soulbind$trimmedResult = true;
		}
	}

	@Inject(method = "onTake", at = @At("HEAD"), require = 0)
	private void soulbind$rememberStacks(CallbackInfo ci) {
		AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
		ItemStack left = self.getSlot(0).getItem();
		ItemStack right = self.getSlot(1).getItem();
		soulbind$leftoverLeft = ItemStack.EMPTY;
		soulbind$leftoverRight = ItemStack.EMPTY;
		if (soulbind$trimmedResult && left.getCount() > 1) {
			soulbind$leftoverLeft = left.copyWithCount(left.getCount() - 1);
		}
		if (right.getCount() > 1 && SoulBind.isSoulBindBook(right)) {
			soulbind$leftoverRight = right.copyWithCount(right.getCount() - 1);
		}
	}

	@Inject(method = "onTake", at = @At("RETURN"), require = 0)
	private void soulbind$returnRest(CallbackInfo ci) {
		AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
		ItemStack left = soulbind$leftoverLeft;
		ItemStack right = soulbind$leftoverRight;
		soulbind$leftoverLeft = ItemStack.EMPTY;
		soulbind$leftoverRight = ItemStack.EMPTY;
		soulbind$trimmedResult = false;
		if (!right.isEmpty()) self.getSlot(1).set(right);
		if (!left.isEmpty()) self.getSlot(0).set(left);
	}
}
