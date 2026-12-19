package com.soulbind.mixin;

import com.soulbind.SoulBind;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

/**
 * Inventory.dropAll() is what scatters a player's items on death.
 * We lift soul-bound items out just before it runs and put them back in the
 * same slots just after, so they never hit the ground.
 */
@Mixin(Inventory.class)
public abstract class InventoryMixin {

	@Unique
	private final Map<Integer, ItemStack> soulbind$kept = new HashMap<>();

	@Inject(method = "dropAll", at = @At("HEAD"))
	private void soulbind$stash(CallbackInfo ci) {
		Inventory self = (Inventory) (Object) this;
		soulbind$kept.clear();
		// Something held on the cursor in a screen is not in a slot: a soul-bound one goes back into a free slot first, so it is kept like the rest.
		ItemStack carried = self.player.containerMenu.getCarried();
		if (!carried.isEmpty() && SoulBind.hasSoulBind(carried)) {
			int free = self.getFreeSlot();
			if (free >= 0) {
				self.setItem(free, carried);
				self.player.containerMenu.setCarried(ItemStack.EMPTY);
			}
		}
		for (int i = 0; i < self.getContainerSize(); i++) {
			ItemStack stack = self.getItem(i);
			boolean attire = com.omnispell.item.Attire.isAttire(stack);
			boolean totemWand = com.omnispell.item.WandItem.keptOnDeath(stack); // a Totem or Dragon Egg core: never lost
			if (attire) com.omnispell.item.Attire.onDeath(stack, self.player, self.player.getRandom());
			if (stack.is(com.omnispell.item.OmniItems.GRIMOIRE) || attire || totemWand || SoulBind.payDeathCost(stack)) {
				soulbind$kept.put(i, stack);
				self.setItem(i, ItemStack.EMPTY);
			}
		}
	}

	@Inject(method = "dropAll", at = @At("RETURN"))
	private void soulbind$restore(CallbackInfo ci) {
		Inventory self = (Inventory) (Object) this;
		for (Map.Entry<Integer, ItemStack> entry : soulbind$kept.entrySet()) {
			self.setItem(entry.getKey(), entry.getValue());
		}
		soulbind$kept.clear();
	}
}
