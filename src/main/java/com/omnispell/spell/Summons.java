package com.omnispell.spell;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Conjured creatures (allies, golems, mounts, decoys) that vanish after a while. */
public final class Summons {
	/** Marks an entity as conjured, so a stray one left by a crash is removed when it next loads. */
	public static final String TAG = "omnispell_summon";
	private static final Set<UUID> ALIVE = new HashSet<>();

	private Summons() {
	}

	/** When each tracked summons goes: a ritual can push this back, so the first scheduled dismissal checks it. */
	private static final java.util.Map<UUID, Long> UNTIL = new java.util.HashMap<>();

	public static void track(Entity entity, int ticks) {
		entity.addTag(TAG);
		ALIVE.add(entity.getUUID());
		UNTIL.put(entity.getUUID(), Tasks.now() + ticks);
		Tasks.later(ticks, () -> expire(entity));
	}

	private static void expire(Entity entity) {
		long until = UNTIL.getOrDefault(entity.getUUID(), 0L);
		long left = until - Tasks.now();
		if (left > 0 && !entity.isRemoved()) {
			Tasks.later((int) left, () -> expire(entity));
			return;
		}
		dismiss(entity);
	}

	/** Lets a summons stay this many ticks from now (no shorter than it already would). */
	public static void extend(Entity entity, int ticks) {
		UNTIL.merge(entity.getUUID(), Tasks.now() + ticks, Math::max);
	}

	public static void dismiss(Entity entity) {
		ALIVE.remove(entity.getUUID());
		UNTIL.remove(entity.getUUID());
		if (entity.isRemoved()) return;
		if (entity.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.POOF, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
		}
		entity.ejectPassengers();
		entity.discard();
	}

	/** True for a conjured entity nobody is keeping track of any more: left over from before a restart. */
	public static boolean isStray(Entity entity) {
		return entity.entityTags().contains(TAG) && !ALIVE.contains(entity.getUUID());
	}
}
