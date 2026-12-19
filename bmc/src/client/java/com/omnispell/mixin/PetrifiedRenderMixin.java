package com.omnispell.mixin;

import com.omnispell.Omnispell;
import com.omnispell.spell.Transfigure;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.WeakHashMap;

/** A creature turned to stone (or ice) is drawn in that stuff, and stands perfectly still. */
@Mixin(LivingEntityRenderer.class)
public abstract class PetrifiedRenderMixin {
	private static final Map<Object, String> omnispell$STONE = new WeakHashMap<>();

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("RETURN"))
	private void omnispell$notePetrified(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		String look = Transfigure.CLIENT.get(entity.getId());
		if (look == null || look.equals("hidden")) {
			omnispell$STONE.remove(state);
			return;
		}
		omnispell$STONE.put(state, look);
		state.walkAnimationPos = 0f;
		state.walkAnimationSpeed = 0f;
		state.ageInTicks = 0f;
	}

	@Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
	private void omnispell$stoneSkin(LivingEntityRenderState state, boolean bodyVisible, boolean translucent, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
		String look = omnispell$STONE.get(state);
		if (look != null) cir.setReturnValue(RenderTypes.entityCutout(Omnispell.id("textures/entity/petrified/" + (look.equals("ice") ? "ice" : "stone") + ".png")));
	}

	@Inject(method = "shouldRenderLayers", at = @At("HEAD"), cancellable = true)
	private void omnispell$noLayers(LivingEntityRenderState state, CallbackInfoReturnable<Boolean> cir) {
		if (omnispell$STONE.containsKey(state)) cir.setReturnValue(false); // no eyes, clothes or glow over the stone
	}
}
