package com.soulbind.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A soul-bound item held on the cursor goes into a free slot before anything else happens at death, so whatever
 * gathers the player's items next (vanilla's drop, or a grave mod) finds it in the inventory and keeps it. The
 * experience Soul Bind armor saves is counted here too, before a grave mod empties the bar.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerDeathMixin {
	@Inject(method = "die", at = @At("HEAD"))
	private void soulbind$stowCarried(DamageSource source, CallbackInfo ci) {
		com.soulbind.SoulBind.stowCarried((ServerPlayer) (Object) this);
		com.soulbind.SoulBind.noteDeath((ServerPlayer) (Object) this);
	}
}
