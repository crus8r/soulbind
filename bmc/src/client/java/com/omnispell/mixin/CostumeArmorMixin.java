package com.omnispell.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.client.costume.CostumeState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor worn under a costume keeps all it does but isn't drawn: the costume is what people see. */
@Mixin(HumanoidArmorLayer.class)
public abstract class CostumeArmorMixin {
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
	private void omnispell$hideUnderCostume(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		if (entity instanceof AbstractClientPlayer player && CostumeState.worn(player) != null) ci.cancel();
	}
}
