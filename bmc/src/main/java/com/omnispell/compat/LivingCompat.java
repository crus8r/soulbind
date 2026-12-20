package com.omnispell.compat;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Newer-Minecraft living-entity calls, answered by 1.21.1's own (injected into LivingEntity). */
public interface LivingCompat {
	/** 1.21.1 has no landing filter: the teleport simply checks for a safe spot. */
	default boolean omni$randomTeleport(double x, double y, double z, boolean particles, TagKey<Block> avoid) {
		return ((LivingEntity) this).randomTeleport(x, y, z, particles);
	}

	default boolean omni$randomTeleport(double x, double y, double z, boolean particles, java.util.function.Predicate<BlockState> allowed) {
		return ((LivingEntity) this).randomTeleport(x, y, z, particles);
	}
}
