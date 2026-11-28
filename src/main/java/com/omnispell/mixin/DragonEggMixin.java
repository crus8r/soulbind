package com.omnispell.mixin;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every dragon's end, however it was slain: a dragon called back with end crystals leaves an egg too. */
@Mixin(EnderDragonFight.class)
public abstract class DragonEggMixin {
	@Inject(method = "setDragonKilled", at = @At("HEAD"))
	private void omnispell$dragonSlain(EnderDragon dragon, CallbackInfo ci) {
		com.omnispell.OmniLoot.dragonSlain(dragon, ((EnderDragonFight) (Object) this).hasPreviouslyKilledDragon());
	}
}
