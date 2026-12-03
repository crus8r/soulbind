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

	/** What a spell makes is not real: a conjured creature or a stand-in leaves no loot and no experience when it falls (no iron from a villager made a golem). */
	@Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
	private void omnispell$noLootFromMagic(net.minecraft.server.level.ServerLevel level, net.minecraft.world.damagesource.DamageSource source, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		var tags = ((LivingEntity) (Object) this).entityTags();
		if (tags.contains(com.omnispell.spell.Summons.TAG) || tags.contains(com.omnispell.spell.Transfigure.STAND_IN)) ci.cancel();
	}
}
