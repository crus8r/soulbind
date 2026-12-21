package com.omnispell.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.omnispell.costume.Speed;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The view widens with speed; at a fast character's sprint it would turn inside out, so it is held to a strong sprint's. */
@Mixin(AbstractClientPlayer.class)
public abstract class SprintViewMixin {
	@ModifyReturnValue(method = "getFieldOfViewModifier", at = @At("RETURN"), require = 0)
	private float omnispell$sprintView(float modifier) {
		return Speed.view((AbstractClientPlayer) (Object) this, modifier);
	}
}
