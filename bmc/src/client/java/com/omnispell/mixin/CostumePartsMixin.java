package com.omnispell.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.client.costume.CostumeState;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The parts of a costume that are switched off: the body is drawn in the costume's skin without them, and the costume's
 * layer then draws them flat, so armor can sit on them. The arm in the player's own view follows the chest's switch.
 */
@Mixin(PlayerRenderer.class)
public abstract class CostumePartsMixin {
	@Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;setModelProperties(Lnet/minecraft/client/player/AbstractClientPlayer;)V", shift = At.Shift.AFTER), require = 0)
	private void omnispell$leaveOffParts(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
		@SuppressWarnings("unchecked")
		PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
		CostumeState.leaveOff(player, model);
	}

	@Inject(method = "renderHand", at = @At("HEAD"), require = 0)
	private void omnispell$ownArm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
		CostumeState.firstPersonArm = true;
	}

	@Inject(method = "renderHand", at = @At("RETURN"), require = 0)
	private void omnispell$ownArmDone(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
		CostumeState.firstPersonArm = false;
	}
}
