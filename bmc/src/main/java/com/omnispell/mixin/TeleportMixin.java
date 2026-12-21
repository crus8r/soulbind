package com.omnispell.mixin;

import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every long move (a waypoint, a portal, a respawn) passes through here: familiars come along. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class TeleportMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"))
	private void omnispell$familiarsCome(double x, double y, double z, float yRot, float xRot, Set<RelativeMovement> relative, CallbackInfo ci) {
		if (relative.isEmpty()) com.omnispell.familiar.Familiars.beforeTeleport(player, x, y, z);
	}
}
