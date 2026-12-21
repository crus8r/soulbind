package com.omnispell.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.omnispell.costume.Strength;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * A character with a sword floor (Savior) never swings a sword for less than that floor. The blow's base damage is
 * raised just before the game scales it by how far the swing has recovered, so a hurried swing and a critical one
 * behave as they would with the stronger sword.
 */
@Mixin(Player.class)
public abstract class SwordFloorMixin {
	@ModifyVariable(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAttackStrengthScale(F)F"), ordinal = 0, require = 0)
	private float omnispell$swordFloor(float base, Entity target, @Local(ordinal = 1) float enchanted) {
		return Strength.swordFloor((Player) (Object) this, base, enchanted);
	}
}
