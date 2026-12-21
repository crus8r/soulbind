package com.omnispell.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.client.costume.CostumeState;
import com.omnispell.costume.Costumes;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Armor worn under a costume keeps all it does but isn't drawn: the costume is what people see. Where a part of the
 * costume is switched off, the armor worn there shows again.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class CostumeArmorMixin {
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
	private void omnispell$hideUnderCostume(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		if (entity instanceof AbstractClientPlayer player && CostumeState.worn(player) != null && CostumeState.off(player) == 0) ci.cancel();
	}

	@Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true, require = 0)
	private void omnispell$hidePiece(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
		if (!(entity instanceof AbstractClientPlayer player) || CostumeState.worn(player) == null) return;
		if (!CostumeState.armorShows(player, slot)) ci.cancel();
	}
}
