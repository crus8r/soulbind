package com.omnispell.mixin;

import com.omnispell.client.ClientState;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A fully shrouded player shows nothing at all: no armour, no hat or robe, nothing in the hands. */
@Mixin({HumanoidArmorLayer.class, ItemInHandLayer.class, CustomHeadLayer.class, ElytraLayer.class})
public abstract class ShroudMixin {
	@Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"), cancellable = true)
	private void omnispell$shroud(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light, LivingEntity entity,
			float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		if (ClientState.isShrouded(entity.getId())) ci.cancel();
	}
}
