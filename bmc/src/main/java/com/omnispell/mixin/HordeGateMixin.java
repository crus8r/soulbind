package com.omnispell.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.petemc.undeadnights.util.RandomExtention;
import net.petemc.undeadnights.world.spawner.HordeSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Undead Nights' hordes come for a player only as often as their power allows (see ThreatScale). Does nothing without the mod. */
@Pseudo
@Mixin(value = HordeSpawner.class, remap = false)
public abstract class HordeGateMixin {
	@Inject(method = "spawnHorde", at = @At("HEAD"), cancellable = true, require = 0)
	private void omnispell$hordeTonight(ServerLevel level, ServerPlayer player, RandomExtention random, CallbackInfoReturnable<HordeSpawner.SpawnHordeResult> cir) {
		if (!com.omnispell.world.ThreatScale.hordeTonight(player)) cir.setReturnValue(HordeSpawner.SpawnHordeResult.DONE);
	}
}
