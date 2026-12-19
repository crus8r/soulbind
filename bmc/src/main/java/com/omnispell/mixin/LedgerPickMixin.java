package com.omnispell.mixin;

import com.omnispell.player.CreativeLedger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Creative pick-block makes a stack out of nothing: the creative ledger counts it. */
@Mixin(Inventory.class)
public abstract class LedgerPickMixin {
	@Shadow
	@Final
	public Player player;

	@Inject(method = "addAndPickItem", at = @At("HEAD"))
	private void omnispell$ledger(ItemStack stack, CallbackInfo ci) {
		if (player instanceof ServerPlayer sp) CreativeLedger.picked(sp, stack);
	}
}
