package com.omnispell.mixin;

import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An enderman does not mind the gaze of a player with a carved-pumpkin core in hand or at the neck, as if they wore the pumpkin. */
@Mixin(EnderMan.class)
public abstract class PumpkinCoreMixin {
	@Inject(method = "isLookingAtMe", at = @At("HEAD"), cancellable = true, require = 0)
	private void omnispell$pumpkinCore(Player player, CallbackInfoReturnable<Boolean> cir) {
		if (com.omnispell.item.CoreAbilities.holding(player, "pumpkin")) cir.setReturnValue(false);
	}
}
