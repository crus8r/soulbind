package com.omnispell.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.client.costume.HeldBlade;
import com.omnispell.costume.OwlForm;
import com.omnispell.item.OmniItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * What a character holds: a weapon or tool in the hand of someone in costume is drawn as that character's blade (in
 * the hand only: it is the same item everywhere else), and an owl's own view shows no hands at all.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class CostumeHandMixin {
	@ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
	private ItemStack omnispell$blade(ItemStack stack, LivingEntity entity, ItemStack same, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers, int light) {
		return HeldBlade.shown(entity, stack, context);
	}

	/** The Aegis Blade shines by its own light. */
	@ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
	private int omnispell$shine(int light, LivingEntity entity, ItemStack stack, ItemDisplayContext context) {
		return HeldBlade.shown(entity, stack, context).is(OmniItems.AEGIS_BLADE) ? LightTexture.FULL_BRIGHT : light;
	}

	@Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
	private void omnispell$owlHasNoHands(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		if (OwlForm.is(player)) ci.cancel();
	}
}
