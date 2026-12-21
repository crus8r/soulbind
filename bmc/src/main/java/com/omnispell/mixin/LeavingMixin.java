package com.omnispell.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A player leaves: their book is put away on the server's own thread, just before the game saves them. */
@Mixin(PlayerList.class)
public abstract class LeavingMixin {
	@Inject(method = "remove", at = @At("HEAD"))
	private void omnispell$leaving(ServerPlayer player, CallbackInfo ci) {
		com.omnispell.Omnispell.leaving(player);
	}
}
