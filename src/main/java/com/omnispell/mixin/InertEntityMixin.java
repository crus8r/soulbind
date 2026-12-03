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
}
