package com.omnispell.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.client.costume.OwlRenderer;
import com.omnispell.costume.OwlForm;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player in the owl's shape is drawn as the owl, and nothing of the player. */
@Mixin(PlayerRenderer.class)
public abstract class OwlRenderMixin {
	@Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
	private void omnispell$owl(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		if (!OwlForm.is(player) || player.isInvisible()) return;
		OwlRenderer.render(player, partialTick, pose, buffers, light);
		ci.cancel();
	}
}
