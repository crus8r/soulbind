package com.omnispell.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.omnispell.client.ClientSettings;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Dark sight: a wizard's eyes make out shapes in the dark. Not the Night Vision
 * effect, only a share of it, so caves and nights are dim instead of black.
 */
@Mixin(LightTexture.class)
public abstract class DarkSightMixin {
	@ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z", ordinal = 0))
	private boolean omnispell$darkSight(boolean nightVision) {
		return nightVision || ClientSettings.get().darkSight > 0;
	}

	@WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
	private float omnispell$darkSightScale(LivingEntity player, float partialTick, Operation<Float> original) {
		float sight = Math.max(0, ClientSettings.get().darkSight);
		if (!player.hasEffect(MobEffects.NIGHT_VISION)) return sight;
		return Math.max(original.call(player, partialTick), sight);
	}
}
