package com.omnispell.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.omnispell.Omnispell;
import com.omnispell.spell.Transfigure;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** A creature turned to stone (or ice) is drawn in that stuff, and stands perfectly still. */
@Mixin(LivingEntityRenderer.class)
public abstract class PetrifiedRenderMixin {
	private static String omnispell$look(Entity entity) {
		String look = Transfigure.CLIENT.get(entity.getId());
		return look == null || look.equals("hidden") ? null : look;
	}

	@ModifyArgs(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
	private void omnispell$still(Args args) {
		if (omnispell$look(args.get(0)) == null) return;
		args.set(1, 0f); // no walking
		args.set(2, 0f);
		args.set(3, 0f); // no breathing or idling
	}

	@ModifyArgs(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;prepareMobModel(Lnet/minecraft/world/entity/Entity;FFF)V"))
	private void omnispell$stillPrepare(Args args) {
		if (omnispell$look(args.get(0)) == null) return;
		args.set(1, 0f);
		args.set(2, 0f);
	}

	@Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
	private void omnispell$stoneSkin(LivingEntity entity, boolean bodyVisible, boolean translucent, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
		String look = omnispell$look(entity);
		if (look != null) cir.setReturnValue(RenderType.entityCutout(Omnispell.id("textures/entity/petrified/" + (look.equals("ice") ? "ice" : "stone") + ".png")));
	}

	/** No eyes, clothes or glow over the stone: its layers are skipped, as they are for a spectator. */
	@ModifyExpressionValue(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isSpectator()Z"))
	private boolean omnispell$noLayers(boolean spectator, @Local(argsOnly = true) LivingEntity entity) {
		return spectator || omnispell$look(entity) != null;
	}
}
