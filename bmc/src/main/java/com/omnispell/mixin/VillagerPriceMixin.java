package com.omnispell.mixin;

import com.omnispell.spell.Haggling;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A charmed villager's prices, and a disenchanted one's. */
@Mixin(Villager.class)
public abstract class VillagerPriceMixin {
	@Inject(method = "updateSpecialPrices", at = @At("TAIL"))
	private void omnispell$haggle(Player player, CallbackInfo ci) {
		Haggling.price((Villager) (Object) this, player);
	}
}
