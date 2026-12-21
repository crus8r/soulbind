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

	/** Each as it is in the world now: one whose chunk was put away and loaded again is a new object. */
	private static final java.util.Map<UUID, Entity> BODIES = new java.util.HashMap<>();

	public static void track(Entity entity, int ticks) {
		UUID id = entity.getUUID();
		entity.addTag(TAG);
		ALIVE.add(id);
		BODIES.put(id, entity);
		UNTIL.put(id, Tasks.now() + ticks);
		Tasks.later(ticks, () -> expire(id));
	}

	private static void expire(UUID id) {
		if (!ALIVE.contains(id)) return;
		long left = UNTIL.getOrDefault(id, 0L) - Tasks.now();
		if (left > 0) Tasks.later((int) left, () -> expire(id));
		else dismiss(BODIES.get(id));
	}

	/** One of these has come into the world, or back into it. */
	public static void loaded(Entity entity) {
		if (ALIVE.contains(entity.getUUID())) BODIES.put(entity.getUUID(), entity);
	}

	/** The world is closing: none of them stays in it. */
	public static void clear() {
		for (Entity e : java.util.List.copyOf(BODIES.values())) dismiss(e);
		ALIVE.clear();
		UNTIL.clear();
		BODIES.clear();
	}

	/** Lets a summons stay this many ticks from now (no shorter than it already would). */
	public static void extend(Entity entity, int ticks) {
		extend(entity.getUUID(), ticks);
	}

	static void extend(UUID id, int ticks) {
		if (ALIVE.contains(id)) UNTIL.merge(id, Tasks.now() + ticks, Math::max);
	}

	public static void dismiss(Entity entity) {
		ALIVE.remove(entity.getUUID());
		UNTIL.remove(entity.getUUID());
		BODIES.remove(entity.getUUID());
		if (entity.isRemoved()) return;
		if (entity.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.POOF, entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
		}
		entity.ejectPassengers();
		entity.discard();
	}

	/** True for a conjured entity nobody is keeping track of any more: left over from before a restart. */
	public static boolean isStray(Entity entity) {
		return entity.getTags().contains(TAG) && !ALIVE.contains(entity.getUUID());
	}
}
