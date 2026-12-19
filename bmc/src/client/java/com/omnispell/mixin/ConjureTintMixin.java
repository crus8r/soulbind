package com.omnispell.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.omnispell.client.ClientState;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A conjured creature takes on the colour of the magic that made it. */
@Mixin(LivingEntityRenderer.class)
public abstract class ConjureTintMixin {
	@ModifyArg(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
			index = 4)
	private int omnispell$tint(int color, @Local(argsOnly = true) LivingEntity entity) {
		Integer tint = ClientState.conjureTints.get(entity.getId());
		return tint == null ? color : (color & 0xFF000000) | (tint & 0xFFFFFF);
	}
}
