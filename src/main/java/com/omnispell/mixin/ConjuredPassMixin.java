package com.omnispell.mixin;

import com.omnispell.spell.Conjuring;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Conjured creatures and players pass through each other instead of shoving: no one is jostled out of a ritual by their own summons. */
@Mixin(Entity.class)
public abstract class ConjuredPassMixin {
	@Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
	private void omnispell$passThrough(Entity other, CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if ((self instanceof Player && Conjuring.passesThrough(other)) || (other instanceof Player && Conjuring.passesThrough(self))) ci.cancel();
	}
}
