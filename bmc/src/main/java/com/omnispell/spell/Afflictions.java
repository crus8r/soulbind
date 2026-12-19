package com.omnispell.spell;

import com.omnispell.Omnispell;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * What some spells leave on a foe, and some on you: a mark that makes everything hit it harder, a weight that
 * drags it down (it cannot leap, and a flyer sinks), and the glide a defense can give you.
 */
public final class Afflictions {
	private Afflictions() {
	}

	/** How much harder everything hits a marked creature. */
	public static final double MARK = 0.3;

	private static final Map<UUID, Long> MARKED = new HashMap<>();
	private static final Map<LivingEntity, Long> HEAVY = new HashMap<>();
	private static final ResourceLocation HEAVY_ID = Omnispell.id("heavy");

	public static void mark(LivingEntity target, int ticks) {
		MARKED.put(target.getUUID(), Tasks.now() + ticks);
	}

	public static boolean marked(LivingEntity e) {
		Long until = MARKED.get(e.getUUID());
		return until != null && until > Tasks.now();
	}

	/** A marked creature takes more of every blow. */
	public static float onHurt(LivingEntity e, float amount) {
		return amount > 0 && marked(e) ? (float) (amount * (1 + MARK)) : amount;
	}

	/** Heavy: it falls like a stone and cannot leap; a flyer sinks. Bosses and the steadfast are not moved. */
	public static void heavy(LivingEntity target, int ticks) {
		if (MobControl.immune(target) || com.omnispell.boss.Bosses.defOf(target) != null) return;
		AttributeInstance gravity = target.getAttribute(Attributes.GRAVITY);
		if (gravity != null) {
			gravity.removeModifier(HEAVY_ID);
			gravity.addTransientModifier(new AttributeModifier(HEAVY_ID, 2.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
		}
		AttributeInstance jump = target.getAttribute(Attributes.JUMP_STRENGTH);
		if (jump != null) {
			jump.removeModifier(HEAVY_ID);
			jump.addTransientModifier(new AttributeModifier(HEAVY_ID, -0.85, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
		HEAVY.put(target, Tasks.now() + ticks);
	}

	public static boolean heavy(LivingEntity e) {
		Long until = HEAVY.get(e);
		return until != null && until > Tasks.now();
	}

	private static void lighten(LivingEntity e) {
		AttributeInstance gravity = e.getAttribute(Attributes.GRAVITY);
		if (gravity != null) gravity.removeModifier(HEAVY_ID);
		AttributeInstance jump = e.getAttribute(Attributes.JUMP_STRENGTH);
		if (jump != null) jump.removeModifier(HEAVY_ID);
	}

	public static void tick(MinecraftServer server) {
		long now = Tasks.now();
		if (!MARKED.isEmpty() && now % 100 == 0) MARKED.values().removeIf(until -> until <= now);
		if (!HEAVY.isEmpty()) {
			Iterator<Map.Entry<LivingEntity, Long>> it = HEAVY.entrySet().iterator();
			while (it.hasNext()) {
				var entry = it.next();
				LivingEntity e = entry.getKey();
				if (now >= entry.getValue() || !e.isAlive() || e.isRemoved()) {
					lighten(e);
					it.remove();
					continue;
				}
				// Gravity does not reach a flyer: it is pressed down instead.
				if (e.isNoGravity() || (e instanceof net.minecraft.world.entity.Mob m && m.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation)) {
					if (!e.onGround()) {
						Vec3 v = e.getDeltaMovement();
						e.setDeltaMovement(v.x * 0.7, Math.min(v.y, -0.35), v.z * 0.7);
						e.hurtMarked = true;
					}
				}
				if (now % 10 == 0 && e.level() instanceof ServerLevel level)
					level.sendParticles(ParticleTypes.ASH, e.getX(), e.getY() + e.getBbHeight() + 0.2, e.getZ(), 3, 0.2, 0.05, 0.2, 0);
			}
		}
		// Gliding: while you fall, you sail forward the way you look.
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (!Modifiers.has(p, "glide") || p.onGround() || p.isInWater() || p.getAbilities().flying || p.isFallFlying() || p.isPassenger()) continue;
			Vec3 v = p.getDeltaMovement();
			if (v.y > -0.02) continue;
			Vec3 look = p.getLookAngle().multiply(1, 0, 1);
			if (look.lengthSqr() < 1e-4) continue;
			look = look.normalize().scale(0.55);
			p.setDeltaMovement(look.x, Math.max(v.y, -0.12), look.z);
			p.hurtMarked = true;
			p.fallDistance = 0;
			if (now % 4 == 0) ((net.minecraft.server.level.ServerLevel) p.level()).sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.2, p.getZ(), 1, 0.2, 0.05, 0.2, 0);
		}
	}

	public static void clear() {
		MARKED.clear();
		for (LivingEntity e : HEAVY.keySet()) lighten(e);
		HEAVY.clear();
	}
}
