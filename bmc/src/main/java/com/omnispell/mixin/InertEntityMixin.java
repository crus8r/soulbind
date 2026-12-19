package com.omnispell.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A petrified creature is solid as stone: others stand on it and walk into it as into a block. */
@Mixin(Entity.class)
public abstract class InertEntityMixin {
	@Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true)
	private void omnispell$stoneIsSolid(Entity other, CallbackInfoReturnable<Boolean> cir) {
		if (com.omnispell.spell.Transfigure.solid((Entity) (Object) this)) cir.setReturnValue(true);
	}

	/** Stone does not burn: a zombie turned to stone in the sun stays a statue, not a torch. */
	@Inject(method = "setRemainingFireTicks", at = @At("HEAD"), cancellable = true)
	private void omnispell$stoneDoesNotBurn(int ticks, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (ticks > 0 && com.omnispell.spell.Transfigure.solid((Entity) (Object) this)) ci.cancel();
	}
}
