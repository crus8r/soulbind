package com.omnispell.mixin;

import com.omnispell.client.costume.CostumeState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A player in costume wears the costume's skin, on the slim model it is drawn for, and no cape of their own: the
 * costume brings its own. Applied late (priority 2000) so a cape mod's change to the skin doesn't win over it.
 */
@Mixin(value = AbstractClientPlayer.class, priority = 2000)
public abstract class CostumeSkinMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void omnispell$costumeSkin(CallbackInfoReturnable<PlayerSkin> cir) {
		String costume = CostumeState.worn((AbstractClientPlayer) (Object) this);
		if (costume == null) return;
		PlayerSkin own = cir.getReturnValue();
		cir.setReturnValue(new PlayerSkin(CostumeState.skin(costume), null, null, own == null ? null : own.elytraTexture(), PlayerSkin.Model.SLIM, true));
	}
}
