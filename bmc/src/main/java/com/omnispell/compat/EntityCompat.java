package com.omnispell.compat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

/** Newer-Minecraft entity calls, answered by 1.21.1's own (injected into Entity). */
public interface EntityCompat {
	default boolean omni$hurtServer(ServerLevel level, DamageSource source, float amount) {
		return ((Entity) this).hurt(source, amount);
	}

	default void omni$snapTo(double x, double y, double z, float yaw, float pitch) {
		((Entity) this).moveTo(x, y, z, yaw, pitch);
	}

	default void omni$snapTo(double x, double y, double z) {
		((Entity) this).moveTo(x, y, z);
	}

	default void omni$snapTo(net.minecraft.world.phys.Vec3 at) {
		((Entity) this).moveTo(at);
	}

	default boolean omni$teleportTo(ServerLevel level, double x, double y, double z, java.util.Set<?> relative, float yaw, float pitch, boolean resetCamera) {
		return ((Entity) this).teleportTo(level, x, y, z, java.util.Set.of(), yaw, pitch);
	}

	default net.minecraft.world.entity.item.ItemEntity omni$spawnAtLocation(ServerLevel level, net.minecraft.world.item.ItemStack stack) {
		return ((Entity) this).spawnAtLocation(stack);
	}

	default net.minecraft.world.entity.item.ItemEntity omni$spawnAtLocation(ServerLevel level, net.minecraft.world.level.ItemLike item) {
		return ((Entity) this).spawnAtLocation(item);
	}

	default boolean omni$startRiding(Entity vehicle, boolean force, boolean sendEvent) {
		return ((Entity) this).startRiding(vehicle, force);
	}
}
