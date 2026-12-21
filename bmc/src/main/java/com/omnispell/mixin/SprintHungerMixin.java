package com.omnispell.mixin;

import com.omnispell.costume.Speed;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A fast character's sprint costs a fraction of the hunger it costs anyone else, so it lasts. */
@Mixin(Player.class)
public abstract class SprintHungerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true, require = 0)
	private float omnispell$sprintHunger(float exhaustion) {
		return Speed.tiring((Player) (Object) this, exhaustion);
	}
}
