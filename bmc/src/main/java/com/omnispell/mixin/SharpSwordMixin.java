package com.omnispell.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.omnispell.costume.Strength;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A sword in Savior's hand counts as three levels of Sharpness sharper, for the blow itself and for its sweep. */
@Mixin(ServerPlayer.class)
public abstract class SharpSwordMixin {
	@ModifyReturnValue(method = "getEnchantedDamage", at = @At("RETURN"), require = 0)
	private float omnispell$sharpened(float enchanted, Entity target, float base, DamageSource source) {
		return Strength.sharpened((ServerPlayer) (Object) this, target, source, base, enchanted);
	}
}
