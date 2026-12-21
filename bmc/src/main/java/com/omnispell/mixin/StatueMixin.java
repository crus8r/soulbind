package com.omnispell.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A statue of you (Effigies) stands on an armour stand: it shows its arms and no base, and it takes blows like a
 * creature, losing health until it breaks, where a plain armour stand falls to two punches.
 */
@Mixin(ArmorStand.class)
public abstract class StatueMixin {
	/** What it wears is only its likeness: no one takes it off. */
	@Inject(method = "interactAt", at = @At("HEAD"), cancellable = true)
	private void omnispell$statueKeepsItsClothes(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.Vec3 at, net.minecraft.world.InteractionHand hand, CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
		if (com.omnispell.spell.Effigies.isStatue((ArmorStand) (Object) this)) cir.setReturnValue(net.minecraft.world.InteractionResult.PASS);
	}

	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	private void omnispell$statueTakesBlows(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		ArmorStand self = (ArmorStand) (Object) this;
		if (!com.omnispell.spell.Effigies.isStatue(self)) return;
		if (self.level().isClientSide || self.isRemoved()) {
			cir.setReturnValue(false);
			return;
		}
		if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) {
			self.discard();
			cir.setReturnValue(true);
			return;
		}
		if (self.invulnerableTime > 10) {
			cir.setReturnValue(false);
			return;
		}
		self.invulnerableTime = 20;
		com.omnispell.spell.Effigies.onHurt(self, source, amount);
		self.setHealth(self.getHealth() - amount);
		self.level().broadcastEntityEvent(self, (byte) 32); // the stand's own wobble when struck
		if (self.getHealth() <= 0) com.omnispell.spell.Effigies.shatter(self);
		cir.setReturnValue(true);
	}
}
