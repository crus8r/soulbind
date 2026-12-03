package com.omnispell.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A creature a spell has set aside (turned to stone, or kept unseen while another stands in for it) cannot be picked out, struck or shoved. */
@Mixin(LivingEntity.class)
public abstract class InertLivingMixin {
	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void omnispell$notPickable(CallbackInfoReturnable<Boolean> cir) {
		if (com.omnispell.spell.Transfigure.inert((LivingEntity) (Object) this)) cir.setReturnValue(false);
	}

	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private void omnispell$notPushable(CallbackInfoReturnable<Boolean> cir) {
		if (com.omnispell.spell.Transfigure.inert((LivingEntity) (Object) this)) cir.setReturnValue(false);
	}
}
