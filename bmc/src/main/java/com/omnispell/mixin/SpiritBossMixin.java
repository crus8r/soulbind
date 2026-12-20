package com.omnispell.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Aerial Hell's element spirits burst three ticks after they land a blow, and are gone. A boss wearing one of their
 * bodies (the Stormcaller Djinn, the Ember Tyrant) keeps the burst, its sound, sparks and what it does to everything
 * near, but stays to fight on, ready to burst again at its next blow. Every other spirit bursts as it always has.
 * Does nothing without Aerial Hell.
 */
@Pseudo
@Mixin(targets = "fr.factionbedrock.aerialhell.Entity.Monster.ElementSpirit.AbstractElementSpiritEntity", remap = false)
public abstract class SpiritBossMixin {
	@Shadow
	@Final
	private static EntityDataAccessor<Boolean> ATTACKING;

	// Aerial Hell is not remapped with Minecraft, so its call to Entity.discard() is named both ways: as in development
	// and as in a normal game (intermediary). Only one matches in any one game.
	@Inject(method = "attackSuicide", at = {
			@At(value = "INVOKE", target = "Lfr/factionbedrock/aerialhell/Entity/Monster/ElementSpirit/AbstractElementSpiritEntity;discard()V"),
			@At(value = "INVOKE", target = "Lfr/factionbedrock/aerialhell/Entity/Monster/ElementSpirit/AbstractElementSpiritEntity;method_31472()V")
	}, cancellable = true, require = 0)
	private void omnispell$bossOutlivesItsBurst(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (com.omnispell.boss.Bosses.defOf(self) == null) return;
		self.getEntityData().set(ATTACKING, false);
		ci.cancel();
	}
}
