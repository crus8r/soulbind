package com.omnispell.mixin;

import com.omnispell.player.Reliquary;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * You're in Grave Danger (in Better MC) handles a player's death itself and never runs vanilla's drop, where the
 * Reliquary catches what falls. Around its death handling: if the player carries a Reliquary, the catch begins, the
 * mod is told not to make a grave (GraveDanger), so it scatters the items instead, and the Reliquary gathers them up.
 * Without a Reliquary nothing changes and the grave is made as usual.
 */
@Pseudo
@Mixin(targets = "com.b1n_ry.yigd.DeathHandler", remap = false)
public abstract class GraveDeathMixin {
	@Inject(method = "onPlayerDeath", at = @At("HEAD"), require = 0)
	private void omnispell$beginCatch(ServerPlayer player, ServerLevel level, Vec3 pos, DamageSource source, CallbackInfo ci) {
		Reliquary.beginForGrave(player);
	}

	@Inject(method = "onPlayerDeath", at = @At("RETURN"), require = 0)
	private void omnispell$endCatch(ServerPlayer player, ServerLevel level, Vec3 pos, DamageSource source, CallbackInfo ci) {
		if (Reliquary.capturing()) Reliquary.end(player);
	}
}
